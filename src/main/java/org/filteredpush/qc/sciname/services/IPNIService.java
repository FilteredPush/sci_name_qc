/** 
 * IPNIService.java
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
import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.filteredpush.qc.sciname.SciNameUtils;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import edu.harvard.mcz.nametools.AuthorNameComparator;
import edu.harvard.mcz.nametools.ICNafpAuthorNameComparator;
import edu.harvard.mcz.nametools.NameComparison;
import edu.harvard.mcz.nametools.NameUsage;
import edu.harvard.mcz.nametools.ScientificNameComparator;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Validation of scientific names against the International Plant Names Index (IPNI, https://www.ipni.org/),
 * through the IPNI API (as used by Kew's pykew client).  IPNI is a nomenclator of the names of seed plants,
 * ferns and lycophytes: it records names and their publication, not their taxonomic status.
 * 
 * Names are looked up by exact name (GET https://www.ipni.org/api/1/search?q=scientific name:{name}, filtered 
 * by rank), leaving out suppressed records, and keeping one of several records with the same name and authorship 
 * (IPNI holds some duplicates).  A name that IPNI does not have is looked up, as a possible misspelling, among the 
 * IPNI names held by the Global Names verifier, and reported as a fuzzy match.  If the IPNI API can not be 
 * queried, names are looked up in the IPNI names held by the Global Names verifier.
 * 
 * Used by the command line batch lookup (-s IPNI); not a source authority for the BDQ tests.
 *
 * @author mole
 */
public class IPNIService implements Validator {

	private static final Log logger = LogFactory.getLog(IPNIService.class);

	/** Name of the service, for retries, circuit breaking and the source authority of results. */
	public static final String SERVICE_NAME = "IPNI";
	/** The IPNI search API. */
	public static final String API = "https://www.ipni.org/api/1/";
	/** Prefix of the LSIDs of IPNI names. */
	public static final String LSID_PREFIX = "urn:lsid:ipni.org:names:";

	/** Infraspecific rank markers, as a regular expression matching one surrounded by spaces. */
	private static final String RANK_MARKERS = " (subsp|ssp|var|subvar|f|forma|subf|nothosubsp|nothovar|convar|prol|lusus|monstr)\\.? ";

	/** How many records to request in one search. */
	private static final int PER_PAGE = 500;

	private static final LookupCache<String,String> RESPONSE_CACHE = new LookupCache<String,String>();

	private static final class SharedClient {
		static final OkHttpClient INSTANCE = ServiceHttpClients.newThrottledClient();
	}

	/** Marks an HTTP 404 response, cached as an empty body. */
	private static final String NOT_FOUND = "\u0000404";

	/**
	 * Construct an IPNIService.
	 */
	public IPNIService() { 
	}

	/** {@inheritDoc} */
	@Override
	public NameUsage validate(NameUsage taxonNameToValidate) throws ServiceException {
		String taxonName = taxonNameToValidate.getScientificName();
		String authorship = taxonNameToValidate.getAuthorship();
		if (SciNameUtils.isEmpty(taxonName)) {
			return null;
		}
		AuthorNameComparator authorNameComparator = new ICNafpAuthorNameComparator(.75d, .5d);
		ScientificNameComparator scientificNameComparator = new ScientificNameComparator();
		List<NameUsage> hits;
		String note = null;
		try {
			hits = lookupName(taxonName);
		} catch (IOException e) {
			logger.warn(e.getMessage());
			note = "IPNI could not be queried (" + e.getMessage() + "), used the IPNI names held by the Global Names verifier";
			hits = lookupNameThroughGlobalNames(taxonName, false);
		}
		NameUsage result = null;
		if (hits.size()==0) {
			// Not found: report the most similar IPNI names known to the Global Names verifier as a fuzzy match.
			List<NameUsage> similar = lookupNameThroughGlobalNames(taxonName, true);
			if (similar.isEmpty()) {
				return null;
			}
			result = similar.get(0);
			NameComparison authorComparison = authorNameComparator.compare(authorship, result.getAuthorship());
			result.setAuthorshipStringEditDistance(authorComparison.getSimilarity());
			NameComparison nameComparison = scientificNameComparator.compareWithoutAuthor(taxonName, result.getCanonicalName());
			result.setNameMatchDescription(nameComparison.getMatchType());
			result.setScientificNameStringEditDistance(nameComparison.getSimilarity());
			result.setMatchDescription(NameComparison.MATCH_FUZZY_SCINAME + "; authorship " + authorComparison.getMatchType()
					+ "; similar names in " + SERVICE_NAME + ": " + describe(similar));
		} else {
			for (NameUsage hit : hits) {
				if (sameName(hit.getCanonicalName(), taxonName) &&
						(SciNameUtils.isEmpty(authorship) || authorship.equals(hit.getAuthorship()))) {
					result = hit;
					result.setMatchDescription(NameComparison.MATCH_EXACT);
					result.setAuthorshipStringEditDistance(1d);
					if (hit.getCanonicalName().equals(taxonName.trim())) {
						result.setNameMatchDescription(NameComparison.MATCH_EXACT);
						result.setScientificNameStringEditDistance(1d);
					} else {
						// the same name, e.g. without its rank marker
						NameComparison nameComparison = scientificNameComparator.compareWithoutAuthor(taxonName, hit.getCanonicalName());
						result.setNameMatchDescription(nameComparison.getMatchType());
						result.setScientificNameStringEditDistance(nameComparison.getSimilarity());
					}
					break;
				}
			}
			if (result==null && hits.size()==1) {
				result = hits.get(0);
				NameComparison authorComparison = authorNameComparator.compare(authorship, result.getAuthorship());
				result.setMatchDescription(authorComparison.getMatchType());
				result.setAuthorshipStringEditDistance(authorComparison.getSimilarity());
				result.setNameMatchDescription(NameComparison.MATCH_EXACT);
				result.setScientificNameStringEditDistance(1d);
			} else if (result==null) {
				// Homonyms: report the one with the most similar authorship, and list them all.
				StringBuffer names = new StringBuffer();
				NameUsage closest = null;
				double closestSimilarity = -1d;
				for (NameUsage hit : hits) {
					names.append("; ").append(hit.getCanonicalName()).append(" ").append(hit.getAuthorship()).append(" ").append(hit.getGuid());
					double similarity = authorNameComparator.compare(authorship, hit.getAuthorship()).getSimilarity();
					if (similarity > closestSimilarity) {
						closest = hit;
						closestSimilarity = similarity;
					}
				}
				result = closest;
				result.setMatchDescription(NameComparison.MATCH_MULTIPLE + " " + names.toString());
				result.setNameMatchDescription(NameComparison.MATCH_EXACT);
				result.setScientificNameStringEditDistance(1d);
				result.setAuthorshipStringEditDistance(closestSimilarity);
			}
		}
		if (note!=null) { 
			result.setMatchDescription(result.getMatchDescription() + "; " + note);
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
	 * Find the names in IPNI that are exactly a scientific name (ignoring case and spacing, and an infraspecific
	 * rank marker absent from the name provided).  Suppressed records are left out, and of several records with the
	 * same name and authorship only the first is kept.
	 *
	 * @param name a scientific name without authorship
	 * @return the matching names, in the order IPNI returns them
	 * @throws IOException if the IPNI API cannot be queried
	 */
	public List<NameUsage> lookupName(String name) throws IOException {
		List<NameUsage> result = new ArrayList<NameUsage>();
		if (SciNameUtils.isEmpty(name)) {
			return result;
		}
		String target = name.trim().replaceAll("\\s+", " ");
		int words = target.split(" ").length;
		String filter;
		if (words==1) {
			filter = "f_familial,f_infrafamilial,f_generic,f_infrageneric";
		} else if (words==2 && !target.contains("\u00D7")) {
			filter = "f_specific";
		} else {
			filter = "f_infraspecific,f_specific";
		}
		String url = API + "search?perPage=" + PER_PAGE + "&q=" + encode("scientific name:" + target) + "&f=" + encode(filter);
		String body = get(url);
		if (body==null) {
			return result;
		}
		List<String> seen = new ArrayList<String>();
		try {
			Object parsed = new JSONParser().parse(body);
			if (parsed instanceof JSONObject && ((JSONObject)parsed).get("results") instanceof JSONArray) {
				for (Object o : (JSONArray)((JSONObject)parsed).get("results")) {
					if (!(o instanceof JSONObject)) { continue; }
					JSONObject record = (JSONObject)o;
					if (!"citation".equals(record.get("recordType")) || Boolean.TRUE.equals(record.get("suppressed"))) {
						continue;
					}
					NameUsage usage = nameUsage(record);
					String key = usage.getCanonicalName() + "|" + usage.getAuthorship();
					if (!usage.getGuid().isEmpty() && sameName(usage.getCanonicalName(), target) && !seen.contains(key)) {
						seen.add(key);
						result.add(usage);
					}
				}
			}
		} catch (org.json.simple.parser.ParseException e) {
			throw new IOException("Not JSON from IPNI: " + e.getMessage(), e);
		}
		return result;
	}

	/**
	 * Look up a name in IPNI by its identifier.
	 *
	 * @param ipniId an IPNI name identifier, e.g. 295763-1, or its LSID
	 * @return the name, or null if IPNI has no name with this identifier
	 * @throws IOException if the IPNI API cannot be queried
	 */
	public NameUsage lookupById(String ipniId) throws IOException {
		if (SciNameUtils.isEmpty(ipniId)) {
			return null;
		}
		String id = ipniId.trim();
		if (id.startsWith(LSID_PREFIX)) {
			id = id.substring(LSID_PREFIX.length());
		}
		String body = get(API + "n/" + encode(id));
		if (body==null) {
			return null;
		}
		try {
			Object parsed = new JSONParser().parse(body);
			return parsed instanceof JSONObject ? nameUsage((JSONObject)parsed) : null;
		} catch (org.json.simple.parser.ParseException e) {
			throw new IOException("Not JSON from IPNI: " + e.getMessage(), e);
		}
	}

	/**
	 * A NameUsage from an IPNI name record.
	 *
	 * @param record an IPNI name (citation) record
	 * @return the name usage
	 */
	static NameUsage nameUsage(JSONObject record) {
		NameUsage result = new NameUsage();
		String id = text(record.get("id"));
		result.setSourceAuthority(SERVICE_NAME);
		result.setScientificName(text(record.get("name")));
		result.setCanonicalName(text(record.get("name")));
		result.setAuthorship(text(record.get("authors")));
		result.setRank(text(record.get("rank")));
		result.setFamily(text(record.get("family")));
		result.setKingdom("Plantae");
		result.setTaxonomicStatus("");
		if (!id.isEmpty()) {
			result.setGuid(LSID_PREFIX + id);
			result.setKey(id.hashCode());
		} else {
			result.setGuid("");
		}
		return result;
	}

	/**
	 * The IPNI names held by the Global Names verifier that match a scientific name.
	 *
	 * @param name a scientific name without authorship
	 * @param fuzzy true for fuzzy matches only (possible misspellings), false for exact matches only
	 * @return the matching names, empty if there are none or the verifier cannot be queried
	 */
	private List<NameUsage> lookupNameThroughGlobalNames(String name, boolean fuzzy) {
		List<NameUsage> result = new ArrayList<NameUsage>();
		List<String> seen = new ArrayList<String>();
		try {
			for (GNIService.Verification match : GNIService.verify(name, GNIService.DATA_SOURCE_IPNI)) {
				if (fuzzy ? !match.isFuzzy() : !match.isExact()) { continue; }
				String canonical = match.getMatchedCanonicalFull().isEmpty() ? match.getMatchedCanonicalSimple() : match.getMatchedCanonicalFull();
				String key = canonical + "|" + match.getMatchedAuthorship();
				if (seen.contains(key)) { continue; }
				seen.add(key);
				NameUsage usage = new NameUsage();
				usage.setSourceAuthority(SERVICE_NAME);
				usage.setScientificName(canonical);
				usage.setCanonicalName(canonical);
				usage.setAuthorship(match.getMatchedAuthorship());
				usage.setKingdom("Plantae");
				usage.setRank("");
				usage.setTaxonomicStatus("");
				String id = ipniIdOf(match);
				usage.setGuid(LSID_PREFIX + id);
				usage.setKey(id.hashCode());
				result.add(usage);
			}
		} catch (IOException e) {
			logger.error(e.getMessage());
		}
		return result;
	}

	/**
	 * The IPNI identifier (e.g. 295763-1) of a match from the Global Names verifier, from its link to IPNI
	 * (https://www.ipni.org/n/{id}), or failing that from its record id.
	 */
	private static String ipniIdOf(GNIService.Verification match) {
		String outlink = match.getOutlink();
		int at = outlink.lastIndexOf("/n/");
		if (at > -1) {
			return outlink.substring(at + 3);
		}
		return match.getRecordId().replaceFirst("^bare-name-", "");
	}

	/**
	 * Compare two scientific names ignoring case and spacing, and ignoring the rank marker of an
	 * infraspecific name if either lacks one (Quercus alba latiloba matches Quercus alba var. latiloba).
	 *
	 * @param aName a scientific name
	 * @param anotherName another scientific name
	 * @return true if they are the same name
	 */
	public static boolean sameName(String aName, String anotherName) {
		if (aName==null || anotherName==null) {
			return false;
		}
		String a = aName.trim().replaceAll("\\s+", " ").toLowerCase();
		String b = anotherName.trim().replaceAll("\\s+", " ").toLowerCase();
		if (a.equals(b)) {
			return true;
		}
		return a.replaceAll(RANK_MARKERS, " ").trim().equals(b.replaceAll(RANK_MARKERS, " ").trim());
	}

	/**
	 * A description of a list of names, for match descriptions.
	 *
	 * @param names the names
	 * @return name, authorship and identifier of each
	 */
	static String describe(List<NameUsage> names) {
		StringBuffer result = new StringBuffer();
		for (NameUsage usage : names) {
			if (result.length()>0) { result.append("; "); }
			result.append(usage.getCanonicalName());
			if (!SciNameUtils.isEmpty(usage.getAuthorship())) { result.append(" ").append(usage.getAuthorship()); }
			result.append(" (").append(usage.getGuid()).append(")");
		}
		return result.toString();
	}

	/**
	 * GET a URL from IPNI, with retries, the circuit breaker, and caching of responses.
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

	private static String encode(String value) {
		try {
			return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
		} catch (UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String text(Object value) {
		return value==null ? "" : value.toString().trim();
	}

	/** Clear cached responses (for tests). */
	public static void clearCaches() {
		RESPONSE_CACHE.clear();
	}
}
