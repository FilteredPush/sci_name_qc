/**
 * COLRetryService.java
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.filteredpush.qc.sciname.SciNameUtils;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import edu.harvard.mcz.nametools.NameComparison;
import edu.harvard.mcz.nametools.NameUsage;

/**
 * Lookups in the Catalogue of Life (COL) that try again, in other ways, for names not found in the
 * latest release, for messy and historical data in a batch lookup (SciNameUtils -s COL_RETRY).  Not
 * used by the BDQ Tests, which use {@link COLService}.
 *
 * <p>Each step is tried only if the ones before it found nothing (a fuzzy match on the name is not
 * taken as found until the last step):</p>
 * <ol>
 *   <li>the latest release of COL (the base release, {@value COLService#LATEST_RELEASE}), as -s COL;</li>
 *   <li>the latest extended release of COL ({@value COLService#LATEST_EXTENDED_RELEASE}), which adds names,
 *   including many historical synonyms, from other sources, as -s COL_EXTENDED;</li>
 *   <li>the ChecklistBank name matching service on the extended release, which matches variants of a name
 *   (e.g. another gender ending) that the exact search does not;</li>
 *   <li>the Global Names verifier, across the data sources in {@link #GLOBAL_NAMES_SOURCES}: where a source
 *   gives the name as a synonym, its current name, and where it gives a variant spelling of the name
 *   (a fuzzy match), that spelling, is looked up in COL;</li>
 *   <li>for a name of at most {@value #MAX_VERNACULAR_WORDS} words, the vernacular (common) names in the
 *   extended release (see {@link #lookupVernacular(NameUsage)});</li>
 *   <li>the most similar names in COL (a fuzzy match, possible misspellings), as -s COL;</li>
 *   <li>otherwise, if Global Names finds the name itself in other sources (e.g. Sherborn's Index Animalium,
 *   which records names without their current status), a result without a COL identifier, whose
 *   match description begins {@value #NOT_IN_COL} and lists those sources.</li>
 * </ol>
 * <p>The match description says which step found the name.  Each step costs requests to ChecklistBank,
 * which asks clients for at most one request a second, so names not found in the base release take
 * several seconds each; repeated names are cached.</p>
 *
 * @author mole
 */
public class COLRetryService implements Validator {

	private static final Log logger = LogFactory.getLog(COLRetryService.class);

	/** Name of the service. */
	public static final String SERVICE_NAME = "Catalogue of Life, with retries";

	/** Beginning of the match description of a name found only outside COL (step 7), which has no COL identifier. */
	public static final String NOT_IN_COL = "Not in COL";

	/** Beginning of the match description of a match on a vernacular name. */
	public static final String VERNACULAR_MATCH = "Vernacular Name Match";

	/** Beginning of the match description of a match found through the Global Names verifier. */
	public static final String GLOBAL_NAMES_MATCH = "Matched Through Global Names";

	/**
	 * The Global Names data sources searched, in order of preference: sources with taxonomic data (current
	 * names of synonyms) first, then sources that record names (Wikispecies, EOL, IPNI, ION, Sherborn's Index
	 * Animalium, the IOC, Clements and Howard &amp; Moore bird lists, Nomenclator Zoologicus, Wikidata).
	 */
	public static final List<Integer> GLOBAL_NAMES_SOURCES = Collections.unmodifiableList(Arrays.asList(
			13, 1, 9, 3, 11, 181, 175, 174, 163, 180, 172, 196, 204, 147,
			2, 12, 167, 168, 183, 185, 187, 189, 205, 207));

	/** Maximum edit distance of a Global Names fuzzy match used as a variant spelling. */
	public static final int MAX_GN_EDIT_DISTANCE = 2;

	/** Maximum number of words in a name looked up as a vernacular name. */
	public static final int MAX_VERNACULAR_WORDS = 4;

	/** Share of the usages with a vernacular name that must be in a taxon for it to stand for the name. */
	public static final double VERNACULAR_MAJORITY = 0.75d;

	/** Minimum number of usages with a vernacular name ending in the name, without an exact one, to find a taxon. */
	public static final int MIN_VERNACULAR_USAGES = 3;

	private static final int VERNACULAR_LIMIT = 500;

	/** Ranks too high for a vernacular name to stand for a taxon at that rank. */
	private static final Set<String> RANKS_TOO_HIGH = new HashSet<String>(Arrays.asList(
			"", "unranked", "other", "domain", "superkingdom", "kingdom", "subkingdom", "infrakingdom",
			"superphylum", "phylum", "subphylum", "infraphylum", "superclass"));

	private final COLService base;
	private final COLService extended;

	/**
	 * Use the latest base and extended releases of the Catalogue of Life.
	 */
	public COLRetryService() {
		base = new COLService(COLService.LATEST_RELEASE);
		extended = new COLService(COLService.LATEST_EXTENDED_RELEASE);
	}

	/** {@inheritDoc}
	 *
	 * The steps in the class description, in order.
	 */
	@Override
	public NameUsage validate(NameUsage taxonNameToValidate) throws ServiceException {
		String taxonName = taxonNameToValidate.getScientificName();
		String authorship = taxonNameToValidate.getAuthorship();
		if (SciNameUtils.isEmpty(taxonName)) {
			return null;
		}
		// 1. the base release
		NameUsage fuzzy = base.validate(taxonNameToValidate);
		if (isFound(fuzzy)) {
			return fuzzy;
		}
		// 2. the extended release
		NameUsage result = extended.validate(taxonNameToValidate);
		if (isFound(result)) {
			result.setMatchDescription(result.getMatchDescription() + "; in the extended release of COL");
			return result;
		}
		if (fuzzy==null) {
			fuzzy = result;
		}
		try {
			// 3. the matching service on the extended release
			result = extended.matchName(taxonName, authorship);
			if (result!=null) {
				result.setMatchDescription("Matched as a " + result.getNameMatchDescription() + " of the name in the extended release of COL");
				return finish(result, taxonNameToValidate);
			}
			// 4. Global Names
			Set<String> elsewhere = new LinkedHashSet<String>();
			result = lookupThroughGlobalNames(taxonNameToValidate, elsewhere);
			if (result!=null) {
				return result;
			}
			// 5. a vernacular name
			if (taxonName.trim().split("\\s+").length <= MAX_VERNACULAR_WORDS) {
				result = lookupVernacular(taxonNameToValidate);
				if (result!=null) {
					return result;
				}
			}
			// 6. a similar name
			String inOtherSources = elsewhere.isEmpty() ? "" : "; " + NOT_IN_COL + " as given; name in: " + String.join(", ", elsewhere);
			if (fuzzy!=null) {
				fuzzy.setMatchDescription(fuzzy.getMatchDescription() + inOtherSources);
				return fuzzy;
			}
			// 7. the name in other sources
			if (!elsewhere.isEmpty()) {
				result = new NameUsage();
				result.setScientificName(taxonName);
				result.setAuthorship(authorship);
				result.setGuid("");
				result.setMatchDescription(NOT_IN_COL + "; name in: " + String.join(", ", elsewhere));
				result.setNameMatchDescription("");
				return finish(result, taxonNameToValidate);
			}
		} catch (IOException e) {
			throw new ServiceException(e.getMessage());
		}
		return null;
	}

	/**
	 * Step 4: the name in the Global Names verifier.  The current names of the name where sources give it as
	 * a synonym, then variant spellings of it (fuzzy matches), are looked up in the base, then the extended
	 * release of COL; the first found is returned.  The sources that have the name itself (an exact match)
	 * are added to elsewhere.  If the verifier cannot be queried, nothing is found (and logged).
	 *
	 * @param input the name to look up
	 * @param elsewhere to which to add the titles of the sources that have the name
	 * @return the match in COL, with a match description beginning {@value #GLOBAL_NAMES_MATCH}, or null
	 * @throws IOException if COL cannot be queried
	 */
	protected NameUsage lookupThroughGlobalNames(NameUsage input, Set<String> elsewhere) throws IOException {
		String taxonName = input.getScientificName().trim();
		List<GNIService.Verification> verifications;
		try {
			verifications = new ArrayList<GNIService.Verification>(GNIService.verify(taxonName, GLOBAL_NAMES_SOURCES, true));
		} catch (IOException e) {
			logger.warn("Global Names verifier not available: " + e.getMessage());
			return null;
		}
		int words = taxonName.split("\\s+").length;
		// exact matches first, then in the order of the sources
		verifications.sort((a, b) -> {
			int byType = Boolean.compare(!a.isExact(), !b.isExact());
			return byType!=0 ? byType : Integer.compare(sourceOrder(a.getDataSourceId()), sourceOrder(b.getDataSourceId()));
		});
		// candidate name to look up in COL, and how it was found
		Map<String,String> currentNames = new LinkedHashMap<String,String>();
		Map<String,String> variants = new LinkedHashMap<String,String>();
		for (GNIService.Verification v : verifications) {
			boolean usable = v.isExact() || (v.isFuzzy() && v.getEditDistance() <= MAX_GN_EDIT_DISTANCE
					&& v.getMatchedCanonicalSimple().split("\\s+").length == words);
			if (!usable) { continue; }
			if (v.isExact()) {
				elsewhere.add(v.getDataSourceTitle());
			}
			String matched = v.getMatchedCanonicalSimple();
			String current = v.getCurrentCanonicalSimple();
			String found = v.isExact() ? "[" + taxonName + "] in " + v.getDataSourceTitle()
					: "[" + matched + "], a variant of [" + taxonName + "], in " + v.getDataSourceTitle();
			if (!SciNameUtils.isEmpty(current) && !current.equals(taxonName) && !current.equals(matched)
					&& !currentNames.containsKey(current)) {
				currentNames.put(current, found + ", a synonym of [" + current + "]");
			}
			if (v.isFuzzy() && !SciNameUtils.isEmpty(matched) && !matched.equals(taxonName) && !variants.containsKey(matched)) {
				variants.put(matched, found);
			}
		}
		for (Map.Entry<String,String> candidate : currentNames.entrySet()) {
			NameUsage result = lookupInCOL(input, candidate.getKey(), "", candidate.getValue());
			if (result!=null) { return result; }
		}
		for (Map.Entry<String,String> candidate : variants.entrySet()) {
			NameUsage result = lookupInCOL(input, candidate.getKey(), input.getAuthorship(), candidate.getValue());
			if (result!=null) { return result; }
		}
		return null;
	}

	/** Look a name found through Global Names up in the base, then the extended release; null if not found in either. */
	private NameUsage lookupInCOL(NameUsage input, String name, String authorship, String how) throws IOException {
		for (COLService release : new COLService[] { base, extended }) {
			if (release.lookupName(name).isEmpty()) {
				continue;
			}
			NameUsage lookup = new NameUsage();
			lookup.setInputDbPK(input.getInputDbPK());
			lookup.setScientificName(name);
			lookup.setAuthorship(authorship);
			lookup.setKingdom(input.getKingdom());
			lookup.setFamily(input.getFamily());
			NameUsage result;
			try {
				result = release.validate(lookup);
			} catch (ServiceException e) {
				throw new IOException(e.getMessage(), e);
			}
			if (isFound(result)) {
				result.setMatchDescription(GLOBAL_NAMES_MATCH + ": " + how + "; [" + name + "] in "
						+ (release==base ? "COL" : "the extended release of COL") + ": " + result.getMatchDescription());
				return finish(result, input);
			}
		}
		return null;
	}

	/**
	 * Look a name up as a vernacular (common) name in the extended release of COL.  The usages with a
	 * vernacular name that is the name, or ends in it (Coot: Common Coot, American Coot), are found, ignoring
	 * case, punctuation, and a plural or possessive s.  The taxon that holds at least
	 * {@value #VERNACULAR_MAJORITY} of them, at the lowest rank (not above class), is the one the name most
	 * likely stands for; within it, if some usages have exactly the name as a vernacular name, the
	 * lowest taxon that holds all of those is returned (Coot: the genus Fulica), otherwise the taxon itself
	 * (Hummingbird: the subfamily Trochilinae), if at least {@value #MIN_VERNACULAR_USAGES} usages were found.
	 * Usages outside that taxon (Motmot is also a vernacular name of a tree) are ignored.
	 *
	 * @param input the name to look up
	 * @return the taxon, with a match description beginning {@value #VERNACULAR_MATCH}, or null if none
	 * @throws ServiceException if COL cannot be queried
	 */
	public NameUsage lookupVernacular(NameUsage input) throws ServiceException {
		String query = input.getScientificName();
		if (SciNameUtils.isEmpty(query)) {
			return null;
		}
		String target = normalizeVernacular(query);
		if (target.isEmpty()) {
			return null;
		}
		List<JSONObject> hits;
		try {
			hits = extended.searchVernacular(query, VERNACULAR_LIMIT);
		} catch (IOException e) {
			throw new ServiceException(e.getMessage());
		}
		List<JSONArray> matching = new ArrayList<JSONArray>();
		List<JSONArray> exact = new ArrayList<JSONArray>();
		for (JSONObject hit : hits) {
			if (!(hit.get("classification") instanceof JSONArray) || !(hit.get("vernacularNames") instanceof JSONArray)) {
				continue;
			}
			boolean isExact = false;
			boolean endsWith = false;
			for (Object v : (JSONArray)hit.get("vernacularNames")) {
				if (v instanceof JSONObject && ((JSONObject)v).get("name")!=null) {
					String name = normalizeVernacular(((JSONObject)v).get("name").toString());
					if (name.equals(target)) {
						isExact = true;
					} else if (name.endsWith(" " + target)) {
						endsWith = true;
					}
				}
			}
			if (isExact) {
				exact.add((JSONArray)hit.get("classification"));
			}
			if (isExact || endsWith) {
				matching.add((JSONArray)hit.get("classification"));
			}
		}
		if (matching.isEmpty() || (exact.isEmpty() && matching.size() < MIN_VERNACULAR_USAGES)) {
			return null;
		}
		// the lowest taxon holding most of the usages
		Map<String,Integer> counts = new HashMap<String,Integer>();
		Map<String,Integer> depths = new HashMap<String,Integer>();
		Map<String,JSONObject> taxa = new HashMap<String,JSONObject>();
		for (JSONArray classification : matching) {
			for (int i = 0; i < classification.size(); i++) {
				if (!(classification.get(i) instanceof JSONObject)) { continue; }
				JSONObject taxon = (JSONObject)classification.get(i);
				String id = text(taxon.get("id"));
				counts.merge(id, 1, Integer::sum);
				depths.putIfAbsent(id, i);
				taxa.putIfAbsent(id, taxon);
			}
		}
		String clade = null;
		for (Map.Entry<String,Integer> count : counts.entrySet()) {
			String id = count.getKey();
			if (count.getValue() >= VERNACULAR_MAJORITY * matching.size() && isLowEnough(taxa.get(id))
					&& (clade==null || depths.get(id) > depths.get(clade))) {
				clade = id;
			}
		}
		if (clade==null) {
			return null;
		}
		// within it, the lowest taxon holding all the usages with exactly the name
		List<JSONArray> exactInClade = new ArrayList<JSONArray>();
		for (JSONArray classification : exact) {
			if (contains(classification, clade)) { exactInClade.add(classification); }
		}
		String taxonId = clade;
		String how;
		if (!exactInClade.isEmpty()) {
			String common = lowestCommonTaxon(exactInClade);
			if (common!=null) { taxonId = common; }
			how = "[" + query + "] is a vernacular name of ";
		} else if (matching.size() >= MIN_VERNACULAR_USAGES) {
			how = counts.get(clade) + " of " + matching.size() + " usages with vernacular names ending in [" + query + "] are in ";
		} else {
			return null;
		}
		NameUsage result;
		try {
			result = extended.lookupTaxonByID(taxonId);
		} catch (IOException e) {
			throw new ServiceException(e.getMessage());
		}
		if (result==null) {
			return null;
		}
		result.setMatchDescription(VERNACULAR_MATCH + ": " + how + result.getCanonicalName()
				+ (SciNameUtils.isEmpty(result.getAuthorship()) ? "" : " " + result.getAuthorship())
				+ " (" + result.getRank() + ") in the extended release of COL");
		result.setNameMatchDescription("Vernacular");
		result.setScientificNameStringEditDistance(0d);
		result.setAuthorshipStringEditDistance(0d);
		return finish(result, input);
	}

	/**
	 * The accepted genera of a genus name in the base and extended releases of COL, other than the name
	 * itself: for a genus name that is a synonym of more than one genus, as a homonym (Calornis, in the base
	 * release a synonym of the butterfly genus Acraea, in the extended release also of the bird genus Aplonis),
	 * all of them, those from the base release first.
	 *
	 * @param genus the genus name
	 * @return the accepted genus names, possibly none
	 * @throws ServiceException if COL cannot be queried
	 */
	public List<String> acceptedGenera(String genus) throws ServiceException {
		Set<String> result = new LinkedHashSet<String>();
		if (SciNameUtils.isEmpty(genus)) {
			return new ArrayList<String>(result);
		}
		try {
			for (COLService release : new COLService[] { base, extended }) {
				for (NameUsage usage : release.lookupName(genus.trim())) {
					String accepted = usage.getAcceptedName();
					if (accepted!=null && accepted.matches("[A-Z][a-z]+") && !accepted.equals(genus.trim())) {
						result.add(accepted);
					}
				}
			}
		} catch (IOException e) {
			throw new ServiceException(e.getMessage());
		}
		return new ArrayList<String>(result);
	}

	/** The lowest taxon (not above class) in all the classifications, or null. */
	private static String lowestCommonTaxon(List<JSONArray> classifications) {
		JSONArray first = classifications.get(0);
		String result = null;
		for (Object o : first) {
			if (!(o instanceof JSONObject)) { continue; }
			String id = text(((JSONObject)o).get("id"));
			boolean inAll = true;
			for (JSONArray other : classifications) {
				if (!contains(other, id)) { inAll = false; break; }
			}
			if (!inAll) { break; }
			if (isLowEnough((JSONObject)o)) { result = id; }
		}
		return result;
	}

	private static boolean contains(JSONArray classification, String id) {
		for (Object o : classification) {
			if (o instanceof JSONObject && id.equals(text(((JSONObject)o).get("id")))) { return true; }
		}
		return false;
	}

	private static boolean isLowEnough(JSONObject taxon) {
		return taxon!=null && !RANKS_TOO_HIGH.contains(text(taxon.get("rank")).toLowerCase(Locale.ROOT));
	}

	/**
	 * Normalize a vernacular name for comparison: lower case, letters only (hyphens as spaces, apostrophes
	 * removed), and a final s removed from each word of more than three letters (plurals and possessives:
	 * Coots, Leachs, Leach's).
	 *
	 * @param name the vernacular name
	 * @return the normalized name, possibly empty
	 */
	public static String normalizeVernacular(String name) {
		if (name==null) { return ""; }
		String s = name.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replace("'", "").replace('-', ' ')
				.replaceAll("[^\\p{L} ]", " ").trim();
		StringBuilder result = new StringBuilder();
		for (String word : s.split("\\s+")) {
			if (word.isEmpty()) { continue; }
			if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
				word = word.substring(0, word.length() - 1);
			}
			if (result.length() > 0) { result.append(' '); }
			result.append(word);
		}
		return result.toString();
	}

	private static int sourceOrder(int dataSourceId) {
		int i = GLOBAL_NAMES_SOURCES.indexOf(dataSourceId);
		return i < 0 ? Integer.MAX_VALUE : i;
	}

	/** Found: a match other than a fuzzy match on the name. */
	private static boolean isFound(NameUsage usage) {
		return usage!=null && usage.getMatchDescription()!=null
				&& !usage.getMatchDescription().startsWith(NameComparison.MATCH_FUZZY_SCINAME);
	}

	/** Set the input values on a result. */
	private static NameUsage finish(NameUsage result, NameUsage input) {
		result.setInputDbPK(input.getInputDbPK());
		result.setOriginalScientificName(input.getScientificName());
		result.setOriginalAuthorship(input.getAuthorship());
		return result;
	}

	private static String text(Object value) {
		return value==null ? "" : value.toString().trim();
	}

	/** {@inheritDoc} */
	@Override
	public List<String> supportedExtensionTerms() {
		return new ArrayList<String>();
	}
}
