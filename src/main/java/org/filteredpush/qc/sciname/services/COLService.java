/**
 * COLService.java
 *
 * Copyright 2026 President and Fellows of Harvard College
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.filteredpush.qc.sciname.services;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.filteredpush.qc.sciname.SciNameUtils;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.json.simple.parser.ParseException;

import edu.harvard.mcz.nametools.AuthorNameComparator;
import edu.harvard.mcz.nametools.ICZNAuthorNameComparator;
import edu.harvard.mcz.nametools.NameComparison;
import edu.harvard.mcz.nametools.NameUsage;
import edu.harvard.mcz.nametools.ScientificNameComparator;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Lookups in the Catalogue of Life (COL), through the ChecklistBank API (https://api.checklistbank.org/),
 * as a scientific name source authority.
 *
 * By default the latest release of COL is used (ChecklistBank dataset "3LR"); a specific release can be
 * used (pinned) by giving its ChecklistBank dataset key (e.g. 317005) or release alias (e.g. COL25, COL26.11).
 * As a bdqval:sourceAuthority: CatalogOfLife:Latest, or CatalogOfLife:{pin_target} (see SciNameSourceAuthority).  Name usages are identified by their COL identifiers, given
 * by the CURIE col:&lt;id&gt; (the prefix col is registered at identifiers.org and Bioregistry, and resolves to
 * the taxon in the latest release, e.g. https://identifiers.org/col:4QHKG); also accepted as input:
 * {@value #TAXON_IRI}&lt;id&gt; (http or https) and the identifiers.org and Bioregistry IRIs.
 *
 * Name searches are exact on the scientific name without authorship
 * (GET /dataset/{key}/nameusage/search?q=&lt;name&gt;&amp;type=EXACT&amp;content=SCIENTIFIC_NAME),
 * optionally restricted to a rank, and the results are compared on the full name, as GBIFService and
 * WoRMSService do.
 *
 * @author mole
 */
public class COLService implements Validator {

	private static final Log logger = LogFactory.getLog(COLService.class);

	/** Name of the service, for retries, circuit breaking, and comments. */
	public static final String SERVICE_NAME = "Catalogue of Life";
	/** ChecklistBank API. */
	public static final String API = "https://api.checklistbank.org";
	/** ChecklistBank dataset key of the latest release of the Catalogue of Life (the base release, e.g. COL26 Base). */
	public static final String LATEST_RELEASE = "3LR";
	/** 
	 * ChecklistBank dataset key of the latest extended release of the Catalogue of Life (e.g. COL26.11 XR), 
	 * which adds names, including many historical synonyms, from other sources to the base release, and 
	 * which the Catalogue of Life web site searches. 
	 */
	public static final String LATEST_EXTENDED_RELEASE = "3LXR";
	/** Prefix of the IRIs of COL taxa and name usages. */
	public static final String TAXON_IRI = "https://www.catalogueoflife.org/data/taxon/";
	/** Prefix of the CURIEs of COL taxa and name usages (registered at identifiers.org and Bioregistry), e.g. col:4QHKG. */
	public static final String CURIE_PREFIX = "col:";

	private static final int SEARCH_LIMIT = 100;
	private static final Pattern ID_PATTERN = Pattern.compile(
			"^(?:https?://(?:www\\.)?catalogueoflife\\.org/data/taxon/|https?://identifiers\\.org/col:|https?://bioregistry\\.io/col:|col:|COL:)([A-Za-z0-9]+)/?$");
	private static final Pattern DATASET_IRI = Pattern.compile(
			"^https?://api\\.checklistbank\\.org/dataset/([0-9]+|3LR)/?$", Pattern.CASE_INSENSITIVE);

	/** Shortest interval in milliseconds between requests to ChecklistBank. */
	private static final long MIN_REQUEST_INTERVAL_MILLIS = 1000L;

	private static final LookupCache<String,String> RESPONSE_CACHE = new LookupCache<String,String>();

	private static final class SharedClient {
		// ChecklistBank asks clients to crawl slowly: one request at a time, at most one per second 
		// (unless configured to be slower).
		static final OkHttpClient INSTANCE = ServiceHttpClients.newThrottledClient(new RequestThrottle(1, 
				Math.max(MIN_REQUEST_INTERVAL_MILLIS, ServiceClientConfig.getMinRequestIntervalMillis()), 
				ServiceClientConfig.getAcquireTimeoutMillis()));
	}

	private final String datasetKey;

	/**
	 * Use the latest release of the Catalogue of Life.
	 */
	public COLService() {
		this(null);
	}

	/**
	 * Use a release of the Catalogue of Life.
	 *
	 * @param datasetKey the ChecklistBank dataset key or alias of the release (e.g. 317005, COL25),
	 *   or null (or Latest) for the latest release.
	 * @throws IllegalArgumentException if datasetKey is not a key or alias (letters, digits, and dots)
	 */
	public COLService(String datasetKey) {
		if (SciNameUtils.isEmpty(datasetKey) || datasetKey.trim().equalsIgnoreCase("Latest")) {
			this.datasetKey = LATEST_RELEASE;
		} else if (datasetKey.trim().matches("^[A-Za-z0-9.]+$")) {
			this.datasetKey = datasetKey.trim();
		} else {
			throw new IllegalArgumentException("Not a ChecklistBank dataset key or alias: [" + datasetKey + "]");
		}
	}

	/**
	 * @return the ChecklistBank dataset key in use.
	 */
	public String getDatasetKey() {
		return datasetKey;
	}

	/**
	 * Extract the ChecklistBank dataset key from a ChecklistBank dataset IRI
	 * (e.g. https://api.checklistbank.org/dataset/3LR/).
	 *
	 * @param iri the IRI
	 * @return the dataset key, or null if iri is not a ChecklistBank dataset IRI.
	 */
	public static String datasetKeyFromIri(String iri) {
		if (iri==null) { return null; }
		Matcher m = DATASET_IRI.matcher(iri.trim());
		return m.matches() ? m.group(1).toUpperCase() : null;
	}

	/**
	 * Extract a COL identifier from a scientificNameID.
	 *
	 * @param scientificNameID in the form col:{id}, https://www.catalogueoflife.org/data/taxon/{id},
	 *   https://identifiers.org/col:{id}, or https://bioregistry.io/col:{id}
	 * @return the identifier, or null if scientificNameID is not in a recognized form.
	 */
	public static String idFromScientificNameID(String scientificNameID) {
		if (scientificNameID==null) { return null; }
		Matcher m = ID_PATTERN.matcher(scientificNameID.trim());
		return m.matches() ? m.group(1) : null;
	}

	/**
	 * Name usages with exactly the given scientific name (without authorship), at any rank.
	 *
	 * @param name the scientific name without authorship
	 * @return the matching name usages, possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<NameUsage> lookupName(String name) throws IOException {
		return lookupTaxonAtRank(name, null);
	}

	/**
	 * Name usages with exactly the given scientific name (without authorship) at the given rank.
	 *
	 * @param name the scientific name without authorship
	 * @param rank the rank (case insensitive, e.g. Order, family), or null for any rank
	 * @return the matching name usages, possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<NameUsage> lookupTaxonAtRank(String name, String rank) throws IOException {
		List<NameUsage> result = new ArrayList<NameUsage>();
		if (SciNameUtils.isEmpty(name)) {
			return result;
		}
		String url = API + "/dataset/" + datasetKey + "/nameusage/search?q=" + encode(name.trim())
			+ "&type=EXACT&content=SCIENTIFIC_NAME&limit=" + SEARCH_LIMIT;
		if (!SciNameUtils.isEmpty(rank)) {
			url = url + "&rank=" + encode(rank.trim().toLowerCase());
		}
		Object response = parse(get(url));
		if (response instanceof JSONObject && ((JSONObject)response).get("result") instanceof JSONArray) {
			Iterator<?> i = ((JSONArray)((JSONObject)response).get("result")).iterator();
			while (i.hasNext()) {
				Object item = i.next();
				if (item instanceof JSONObject) {
					NameUsage usage = nameUsageFromSearchResult((JSONObject)item);
					if (usage!=null && sameNameIgnoringRankMarkers(usage.getCanonicalName(), name)
							&& (SciNameUtils.isEmpty(rank) || usage.getRank().equalsIgnoreCase(rank.trim()))) {
						result.add(usage);
					}
				}
			}
		}
		return result;
	}

	/** Infraspecific rank markers that COL includes in its scientific names (e.g. "Eucalyptus camaldulensis subsp. arida"). */
	private static final Pattern RANK_MARKER = Pattern.compile(
			"\\s(?:subsp|ssp|var|subvar|f|forma|subf|nothosubsp|nothovar|nothof|cv)\\.?(?=\\s)", Pattern.CASE_INSENSITIVE);

	/**
	 * Compare two scientific names without authorship, case insensitive, ignoring infraspecific rank markers,
	 * so that a name assembled from dwc:genericName, dwc:specificEpithet and dwc:infraspecificEpithet
	 * ("Eucalyptus camaldulensis arida") matches COL's name with its rank marker
	 * ("Eucalyptus camaldulensis subsp. arida").  The rank, where it matters, is compared separately.
	 *
	 * @param colName the scientific name as given by COL
	 * @param name the name searched for
	 * @return true if the names are the same apart from case, whitespace and infraspecific rank markers
	 */
	public static boolean sameNameIgnoringRankMarkers(String colName, String name) {
		if (colName==null || name==null) { return false; }
		if (colName.trim().equalsIgnoreCase(name.trim())) { return true; }
		return stripRankMarkers(colName).equalsIgnoreCase(stripRankMarkers(name));
	}

	private static String stripRankMarkers(String name) {
		String result = " " + name.trim().replaceAll("\\s+", " ") + " ";
		result = RANK_MARKER.matcher(result).replaceAll("");
		return result.trim();
	}

	/**
	 * Name usages for a name, as GBIFService.searchForTaxon, WoRMSService.lookupTaxon, and
	 * IRMNGService.lookupTaxon provide them: exact matches on the name without authorship,
	 * at any rank.  The authorship is compared by the caller.
	 *
	 * @param name the scientific name without authorship
	 * @param authorship the authorship, not used in the search
	 * @return the matching name usages, possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<NameUsage> lookupTaxon(String name, String authorship) throws IOException {
		return lookupName(name);
	}

	/** Maximum edit distance between a name and a similar name (a possible misspelling). */
	public static final int MAX_EDIT_DISTANCE = 2;
	/** Minimum similarity, 1 - (edit distance / length of the longer name), of a similar name. */
	public static final double MIN_SIMILARITY = 0.8d;
	private static final int FUZZY_LIMIT = 50;

	/**
	 * Names in COL similar to a name that is not found, as possible misspellings of it: a fuzzy search
	 * (GET /dataset/{key}/nameusage/search?type=FUZZY), filtered to names with the same number of words,
	 * an edit distance (Levenshtein, case insensitive) of at most {@value #MAX_EDIT_DISTANCE}, and a similarity of
	 * at least {@value #MIN_SIMILARITY}, ordered from the most similar.  The name itself is not included.
	 * These are candidates to report, not matches.
	 *
	 * @param name the scientific name without authorship
	 * @param rank the rank, or null for any rank
	 * @return the similar name usages, each with its similarity as its scientific name string edit distance
	 *   and MATCH_FUZZY_SCINAME as its name match description, possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<NameUsage> lookupSimilarNames(String name, String rank) throws IOException {
		List<NameUsage> result = new ArrayList<NameUsage>();
		if (SciNameUtils.isEmpty(name)) {
			return result;
		}
		String target = name.trim();
		int words = target.split("\\s+").length;
		String url = API + "/dataset/" + datasetKey + "/nameusage/search?q=" + encode(target)
			+ "&type=FUZZY&content=SCIENTIFIC_NAME&limit=" + FUZZY_LIMIT;
		if (!SciNameUtils.isEmpty(rank)) {
			url = url + "&rank=" + encode(rank.trim().toLowerCase());
		}
		Object response = parse(get(url));
		if (response instanceof JSONObject && ((JSONObject)response).get("result") instanceof JSONArray) {
			for (Object item : (JSONArray)((JSONObject)response).get("result")) {
				if (item instanceof JSONObject) {
					NameUsage usage = nameUsageFromSearchResult((JSONObject)item);
					if (usage==null) { continue; }
					String candidate = usage.getCanonicalName();
					if (candidate.equalsIgnoreCase(target) || candidate.split("\\s+").length!=words) { continue; }
					if (!SciNameUtils.isEmpty(rank) && !usage.getRank().equalsIgnoreCase(rank.trim())) { continue; }
					int distance = StringUtils.getLevenshteinDistance(target.toLowerCase(), candidate.toLowerCase());
					double similarity = 1d - ((double)distance / Math.max(target.length(), candidate.length()));
					if (distance<=MAX_EDIT_DISTANCE && similarity>=MIN_SIMILARITY) {
						usage.setNameMatchDescription(NameComparison.MATCH_FUZZY_SCINAME);
						usage.setScientificNameStringEditDistance(similarity);
						result.add(usage);
					}
				}
			}
		}
		result.sort((a, b) -> Double.compare(b.getScientificNameStringEditDistance(), a.getScientificNameStringEditDistance()));
		return result;
	}

	/**
	 * Describe similar names (possible misspellings), for a comment.
	 *
	 * @param similar the result of lookupSimilarNames
	 * @return e.g. "Morus L. (genus, accepted, col:5VCQ); ...", or an empty string
	 */
	public static String describe(List<NameUsage> similar) {
		StringBuffer result = new StringBuffer();
		for (NameUsage usage : similar) {
			if (result.length()>0) { result.append("; "); }
			result.append(usage.getCanonicalName());
			if (!SciNameUtils.isEmpty(usage.getAuthorship())) { result.append(" ").append(usage.getAuthorship()); }
			result.append(" (").append(usage.getRank()).append(", ").append(usage.getTaxonomicStatus().toLowerCase())
				.append(", ").append(usage.getGuid()).append(")");
		}
		return result.toString();
	}

	/**
	 * The name usage with a COL identifier.
	 *
	 * @param id the COL identifier (e.g. 44LVK)
	 * @return the name usage, or null if there is none with that identifier
	 * @throws IOException if COL cannot be queried
	 */
	public NameUsage lookupTaxonByID(String id) throws IOException {
		if (SciNameUtils.isEmpty(id) || !id.trim().matches("^[A-Za-z0-9]+$")) {
			return null;
		}
		String body = get(API + "/dataset/" + datasetKey + "/nameusage/" + encode(id.trim()));
		if (body==null) {
			return null;
		}
		Object usage = parse(body);
		if (!(usage instanceof JSONObject)) {
			return null;
		}
		// The classification of a synonym is that of its accepted name.
		JSONObject u = (JSONObject)usage;
		String classificationId = id.trim();
		if (u.get("accepted") instanceof JSONObject) {
			Object acceptedId = ((JSONObject)u.get("accepted")).get("id");
			if (acceptedId!=null) { classificationId = acceptedId.toString(); }
		}
		JSONArray classification = null;
		String classBody = get(API + "/dataset/" + datasetKey + "/taxon/" + encode(classificationId) + "/classification");
		if (classBody!=null) {
			Object c = parse(classBody);
			if (c instanceof JSONArray) { classification = (JSONArray)c; }
		}
		return nameUsage(u, classification);
	}

	/**
	 * Match a name with the ChecklistBank name matching service (GET /dataset/{key}/match/nameusage), which
	 * also matches variants of a name (e.g. another gender ending, or a different spelling of the same name
	 * in the ChecklistBank names index) that the exact search does not.  Only a match of the name itself
	 * (type exact, variant or canonical) is returned, not a match of a higher rank (e.g. the genus only),
	 * an ambiguous match, or no match.
	 *
	 * @param name the scientific name without authorship
	 * @param authorship the authorship, or null or empty
	 * @return the matched name usage, with its classification, and the match type (exact, variant or
	 *   canonical) as its name match description, or null if there is no match of the name
	 * @throws IOException if COL cannot be queried
	 */
	public NameUsage matchName(String name, String authorship) throws IOException {
		if (SciNameUtils.isEmpty(name)) {
			return null;
		}
		String url = API + "/dataset/" + datasetKey + "/match/nameusage?q=" + encode(name.trim());
		if (!SciNameUtils.isEmpty(authorship)) {
			url = url + "&authorship=" + encode(authorship.trim());
		}
		Object response = parse(get(url));
		if (!(response instanceof JSONObject)) {
			return null;
		}
		String type = text(((JSONObject)response).get("type")).toLowerCase();
		if (!(type.equals("exact") || type.equals("variant") || type.equals("canonical"))) {
			return null;
		}
		Object usage = ((JSONObject)response).get("usage");
		if (!(usage instanceof JSONObject)) {
			return null;
		}
		NameUsage result = lookupTaxonByID(text(((JSONObject)usage).get("id")));
		if (result!=null) {
			result.setNameMatchDescription(type);
		}
		return result;
	}

	/**
	 * Name usages with a vernacular (common) name matching a search string
	 * (GET /dataset/{key}/nameusage/search?content=VERNACULAR_NAME), each with its classification
	 * and its vernacular names.
	 *
	 * @param vernacularName the vernacular name to search for
	 * @param limit the maximum number of usages to return
	 * @return the search results (JSON objects with usage, classification and vernacularNames), possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<JSONObject> searchVernacular(String vernacularName, int limit) throws IOException {
		List<JSONObject> result = new ArrayList<JSONObject>();
		if (SciNameUtils.isEmpty(vernacularName)) {
			return result;
		}
		String url = API + "/dataset/" + datasetKey + "/nameusage/search?q=" + encode(vernacularName.trim())
			+ "&content=VERNACULAR_NAME&limit=" + limit;
		Object response = parse(get(url));
		if (response instanceof JSONObject && ((JSONObject)response).get("result") instanceof JSONArray) {
			for (Object item : (JSONArray)((JSONObject)response).get("result")) {
				if (item instanceof JSONObject) {
					result.add((JSONObject)item);
				}
			}
		}
		return result;
	}

	/**
	 * The scientific names of the synonyms of an accepted taxon.
	 *
	 * @param id the COL identifier of the accepted taxon
	 * @return the synonyms' name usages (without classification), possibly none
	 * @throws IOException if COL cannot be queried
	 */
	public List<NameUsage> lookupSynonyms(String id) throws IOException {
		List<NameUsage> result = new ArrayList<NameUsage>();
		if (SciNameUtils.isEmpty(id)) { return result; }
		String body = get(API + "/dataset/" + datasetKey + "/taxon/" + encode(id.trim()) + "/synonyms");
		if (body==null) { return result; }
		Object response = parse(body);
		if (response instanceof JSONObject) {
			for (String group : new String[] { "homotypic", "heterotypic", "misapplied" }) {
				Object list = ((JSONObject)response).get(group);
				if (list instanceof JSONArray) {
					for (Object s : (JSONArray)list) {
						if (s instanceof JSONObject) {
							NameUsage usage = nameUsage((JSONObject)s, null);
							if (usage!=null) { result.add(usage); }
						}
					}
				}
			}
		}
		return result;
	}

	/** {@inheritDoc}
	 *
	 * Exact match on the name without authorship, then comparison of the authorship: an exact match
	 * on both, or on the name when no authorship is given, gives MATCH_EXACT; with several name usages and none exact, the closest authorship is
	 * returned with MATCH_MULTIPLE and the list of candidates.
	 */
	@Override
	public NameUsage validate(NameUsage taxonNameToValidate) throws ServiceException {
		String taxonName = taxonNameToValidate.getScientificName();
		String authorship = taxonNameToValidate.getAuthorship();
		if (SciNameUtils.isEmpty(taxonName)) {
			return null;
		}
		AuthorNameComparator authorNameComparator = AuthorNameComparator.authorNameComparatorFactory(authorship, taxonNameToValidate.getKingdom());
		ScientificNameComparator scientificNameComparator = new ScientificNameComparator();
		List<NameUsage> hits;
		try {
			hits = lookupName(taxonName);
		} catch (IOException e) {
			throw new ServiceException(e.getMessage());
		}
		NameUsage result = null;
		if (hits.size()==0) {
			// Not found: report the most similar names (possible misspellings) as a fuzzy match, which
			// is not an exact match.
			List<NameUsage> similar;
			try {
				similar = lookupSimilarNames(taxonName, null);
			} catch (IOException e) {
				throw new ServiceException(e.getMessage());
			}
			if (similar.isEmpty()) {
				return null;
			}
			result = similar.get(0);
			NameComparison authorComparison = authorNameComparator.compare(authorship, result.getAuthorship());
			result.setAuthorshipStringEditDistance(authorComparison.getSimilarity());
			result.setMatchDescription(NameComparison.MATCH_FUZZY_SCINAME + "; authorship " + authorComparison.getMatchType()
					+ "; similar names in " + SERVICE_NAME + ": " + describe(similar));
			result.setInputDbPK(taxonNameToValidate.getInputDbPK());
			result.setOriginalScientificName(taxonName);
			result.setOriginalAuthorship(authorship);
			result.setAuthorComparator(authorNameComparator);
			return result;
		}
		// An exact match on the name and authorship, or, if no authorship is given, on the name: the
		// provided name is matched, with no authorship to compare (as validation data dataID 230 expects).
		for (NameUsage hit : hits) {
			if (hit.getCanonicalName().equals(taxonName) &&
					(SciNameUtils.isEmpty(authorship) || authorship.equals(hit.getAuthorship()))) {
				result = hit;
				result.setMatchDescription(NameComparison.MATCH_EXACT);
				result.setNameMatchDescription(NameComparison.MATCH_EXACT);
				result.setAuthorshipStringEditDistance(1d);
				result.setScientificNameStringEditDistance(1d);
				break;
			}
		}
		if (result==null && hits.size()==1) {
			result = hits.get(0);
			NameComparison authorComparison = authorNameComparator.compare(authorship, result.getAuthorship());
			result.setMatchDescription(authorComparison.getMatchType());
			result.setAuthorshipStringEditDistance(authorComparison.getSimilarity());
			NameComparison nameComparison = scientificNameComparator.compareWithoutAuthor(taxonName, result.getCanonicalName());
			result.setNameMatchDescription(nameComparison.getMatchType());
			result.setScientificNameStringEditDistance(nameComparison.getSimilarity());
		} else if (result==null) {
			StringBuffer names = new StringBuffer();
			NameUsage closest = null;
			for (NameUsage hit : hits) {
				names.append("; ").append(hit.getCanonicalName()).append(" ").append(hit.getAuthorship()).append(" ").append(hit.getTaxonomicStatus());
				if (closest==null || ICZNAuthorNameComparator.calulateSimilarityOfAuthor(closest.getAuthorship(), authorship)
						< ICZNAuthorNameComparator.calulateSimilarityOfAuthor(hit.getAuthorship(), authorship)) {
					closest = hit;
				}
			}
			result = closest;
			result.setMatchDescription(NameComparison.MATCH_MULTIPLE + " " + names.toString());
			result.setNameMatchDescription(NameComparison.MATCH_EXACT);
			result.setScientificNameStringEditDistance(1d);
			result.setAuthorshipStringEditDistance(ICZNAuthorNameComparator.calulateSimilarityOfAuthor(authorship, result.getAuthorship()));
		}
		result.setInputDbPK(taxonNameToValidate.getInputDbPK());
		result.setOriginalScientificName(taxonName);
		result.setOriginalAuthorship(authorship);
		result.setAuthorComparator(authorNameComparator);
		return result;
	}

	/** {@inheritDoc} */
	@Override
	public List<String> supportedExtensionTerms() {
		return new ArrayList<String>();
	}

	/**
	 * A NameUsage from a ChecklistBank name usage search result (a usage with its classification).
	 *
	 * @param item a search result
	 * @return the name usage, or null if item has none
	 */
	static NameUsage nameUsageFromSearchResult(JSONObject item) {
		if (!(item.get("usage") instanceof JSONObject)) {
			return null;
		}
		Object classification = item.get("classification");
		return nameUsage((JSONObject)item.get("usage"), classification instanceof JSONArray ? (JSONArray)classification : null);
	}

	/**
	 * A NameUsage from a ChecklistBank name usage and its classification.  The classification gives
	 * the higher taxa (kingdom, phylum, class, order, superfamily, family, subfamily, tribe, subtribe, genus);
	 * the usage itself (which a search result's classification includes) is skipped.
	 *
	 * @param usage a ChecklistBank name usage (with id, name, status, and for a synonym accepted)
	 * @param classification the classification, from the root, or null
	 * @return the name usage
	 */
	/** ChecklistBank ranks at or below the family, which end the part of a classification above the family. */
	private static final Set<String> RANKS_AT_OR_BELOW_FAMILY = new HashSet<String>(Arrays.asList(
			"family", "subfamily", "infrafamily", "supertribe", "tribe", "subtribe", "infratribe",
			"genus", "subgenus", "infrageneric name", "section", "subsection", "series",
			"species aggregate", "species", "subspecies", "infraspecific name", "variety", "form"));

	static NameUsage nameUsage(JSONObject usage, JSONArray classification) {
		Object nameObject = usage.get("name");
		if (!(nameObject instanceof JSONObject)) {
			return null;
		}
		JSONObject name = (JSONObject)nameObject;
		String id = text(usage.get("id"));
		NameUsage result = new NameUsage();
		result.setSourceAuthority(SERVICE_NAME);
		result.setScientificName(text(name.get("scientificName")));
		result.setCanonicalName(text(name.get("scientificName")));
		result.setAuthorship(text(name.get("authorship")));
		result.setRank(text(name.get("rank")));
		result.setTaxonomicStatus(text(usage.get("status")).toUpperCase().replace(' ', '_'));
		if (!id.isEmpty()) {
			result.setGuid(CURIE_PREFIX + id);
			result.setKey(id.hashCode());
			result.setAcceptedKey(id.hashCode());
		}
		if (usage.get("accepted") instanceof JSONObject) {
			JSONObject accepted = (JSONObject)usage.get("accepted");
			String acceptedId = text(accepted.get("id"));
			if (!acceptedId.isEmpty()) { result.setAcceptedKey(acceptedId.hashCode()); }
			if (accepted.get("name") instanceof JSONObject) {
				result.setAcceptedName(text(((JSONObject)accepted.get("name")).get("scientificName")));
				result.setAcceptedAuthorship(text(((JSONObject)accepted.get("name")).get("authorship")));
			}
		} else {
			result.setAcceptedName(result.getScientificName());
			result.setAcceptedAuthorship(result.getAuthorship());
		}
		if (classification!=null) {
			Map<String,String> ranks = new LinkedHashMap<String,String>();
			for (Object o : classification) {
				if (o instanceof JSONObject) {
					JSONObject taxon = (JSONObject)o;
					String rank = text(taxon.get("rank")).toLowerCase();
					if (!text(taxon.get("id")).equals(id) && !ranks.containsKey(rank)) {
						ranks.put(rank, text(taxon.get("name")));
					}
				}
			}
			// The names above the family, at any rank: those before the first rank at or below the family.
			List<String> namesAboveFamily = new ArrayList<String>();
			for (Object o : classification) {
				if (o instanceof JSONObject) {
					JSONObject taxon = (JSONObject)o;
					if (text(taxon.get("id")).equals(id)) { break; }
					if (RANKS_AT_OR_BELOW_FAMILY.contains(text(taxon.get("rank")).toLowerCase())) { break; }
					namesAboveFamily.add(text(taxon.get("name")));
				}
			}
			result.setNamesAboveFamily(namesAboveFamily);
			if (ranks.containsKey("kingdom")) { result.setKingdom(ranks.get("kingdom")); }
			if (ranks.containsKey("phylum")) { result.setPhylum(ranks.get("phylum")); }
			if (ranks.containsKey("class")) { result.setTclass(ranks.get("class")); }
			if (ranks.containsKey("order")) { result.setOrder(ranks.get("order")); }
			if (ranks.containsKey("superfamily")) { result.setSuperfamily(ranks.get("superfamily")); }
			if (ranks.containsKey("family")) { result.setFamily(ranks.get("family")); }
			if (ranks.containsKey("subfamily")) { result.setSubfamily(ranks.get("subfamily")); }
			if (ranks.containsKey("tribe")) { result.setTribe(ranks.get("tribe")); }
			if (ranks.containsKey("subtribe")) { result.setSubtribe(ranks.get("subtribe")); }
			if (ranks.containsKey("genus")) { result.setGenus(ranks.get("genus")); }
		}
		// A name at one of these ranks is its own value at that rank.
		String rank = result.getRank().toLowerCase();
		if (rank.equals("kingdom") && result.getKingdom()==null) { result.setKingdom(result.getCanonicalName()); }
		if (rank.equals("genus") && result.getGenus()==null) { result.setGenus(result.getCanonicalName()); }
		return result;
	}

	private static String text(Object value) {
		return value==null ? "" : value.toString().trim();
	}

	private static String encode(String value) {
		try {
			return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
		} catch (UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object parse(String json) throws IOException {
		if (json==null) { return null; }
		try {
			return new JSONParser().parse(json);
		} catch (ParseException e) {
			throw new IOException("Not JSON from " + SERVICE_NAME + ": " + e.getMessage(), e);
		}
	}

	/** Marks an HTTP 404 response, cached as an empty body. */
	private static final String NOT_FOUND = "\u0000404";

	/**
	 * GET a URL from ChecklistBank, with retries, the circuit breaker, and caching of responses.
	 *
	 * @param url the URL
	 * @return the body, or null if the response is 404 (not found)
	 * @throws IOException if the service cannot be queried
	 */
	private static String get(final String url) throws IOException {
		String body;
		try {
			body = RESPONSE_CACHE.getOrLoad(url, () -> ServiceRetrier.execute(SERVICE_NAME, url, () -> {
				Request request = new Request.Builder().url(url)
						.header("Accept", "application/json")
						.header("User-Agent", ServiceClientConfig.getUserAgent())
						.build();
				try (Response response = SharedClient.INSTANCE.newCall(request).execute()) {
					if (response.code()==404) {
						return NOT_FOUND;
					}
					if (!response.isSuccessful()) {
						throw new HttpStatusException(response.code(), response.message(), 
								response.headers().toMultimap(), response.body()==null ? null : response.body().string());
					}
					return response.body()==null ? "" : response.body().string();
				}
			}));
		} catch (ServiceException e) {
			throw new IOException(SERVICE_NAME + " not available: " + e.getMessage(), e);
		}
		logger.debug(url);
		return NOT_FOUND.equals(body) ? null : body;
	}

	/**
	 * Clear cached responses (for tests).
	 */
	public static void clearCaches() {
		RESPONSE_CACHE.clear();
	}
}
