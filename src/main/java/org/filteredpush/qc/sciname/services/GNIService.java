/**
 * GNIService.java
 *
 * Copyright 2022-2026 President and Fellows of Harvard College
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
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.json.simple.parser.ParseException;

import edu.harvard.mcz.nametools.NameAuthorshipParse;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Requests to the Global Names services: the Global Names parser (https://parser.globalnames.org/),
 * which splits a scientific name string into its canonical form and authorship, and the Global Names
 * verifier (https://verifier.globalnames.org/), which finds a name in the data sources that Global Names
 * holds (the Catalogue of Life, IPNI, Index Fungorum, WoRMS, the GBIF Backbone Taxonomy, and others).
 * (The Global Names Index and resolver that this class once queried are retired.)
 *
 * Requests go through the shared HTTP client, with the retries, circuit breaker, request throttle and
 * user agent of {@link ServiceClientConfig}, and responses are cached.
 *
 * @author mole
 * @version $Id: $Id
 */
public class GNIService {

	private static final Log logger = LogFactory.getLog(GNIService.class);

	/** Name of the Global Names parser, for retries and circuit breaking. */
	public static final String PARSER_SERVICE_NAME = "Global Names parser";
	/** Name of the Global Names verifier, for retries and circuit breaking. */
	public static final String VERIFIER_SERVICE_NAME = "Global Names verifier";

	// private static String parserEndpoint = "https://resolver.globalnames.org/name_resolvers.json";

	// New end point for parser - distinct from validator
	private static String parserEndpoint = "https://parser.globalnames.org/api/v1/";

	/** The Global Names verifier, API version 1. */
	public static final String VERIFIER_ENDPOINT = "https://verifier.globalnames.org/api/v1/verifications/";

	/** Global Names verifier data source: the Catalogue of Life. */
	public static final int DATA_SOURCE_COL = 1;
	/** Global Names verifier data source: Index Fungorum. */
	public static final int DATA_SOURCE_INDEX_FUNGORUM = 5;
	/** Global Names verifier data source: the World Register of Marine Species. */
	public static final int DATA_SOURCE_WORMS = 9;
	/** Global Names verifier data source: the GBIF Backbone Taxonomy. */
	public static final int DATA_SOURCE_GBIF_BACKBONE = 11;
	/** Global Names verifier data source: the International Plant Names Index. */
	public static final int DATA_SOURCE_IPNI = 167;

	/** Global Names verifier match type of an exact match on the canonical form of the name. */
	public static final String MATCH_EXACT = "Exact";
	/** Global Names verifier match type of a fuzzy match on the canonical form of the name. */
	public static final String MATCH_FUZZY = "Fuzzy";

	private static final LookupCache<String,String> RESPONSE_CACHE = new LookupCache<String,String>();

	private static final class SharedClient {
		static final OkHttpClient INSTANCE = ServiceHttpClients.newThrottledClient();
	}

	/**
	 * GET a URL from a Global Names service, with retries, the circuit breaker, and caching of responses.
	 *
	 * @param serviceName the name of the service, for retries and circuit breaking
	 * @param url the URL
	 * @return the body of the response
	 * @throws IOException if the service cannot be queried or does not respond with success
	 */
	private static String get(final String serviceName, final String url) throws IOException {
		try {
			return RESPONSE_CACHE.getOrLoad(url, () -> ServiceRetrier.execute(serviceName, url, () -> {
				Request request = new Request.Builder().url(url)
						.header("Accept", "application/json")
						.header("User-Agent", ServiceClientConfig.getUserAgent())
						.build();
				try (Response response = SharedClient.INSTANCE.newCall(request).execute()) {
					if (!response.isSuccessful()) {
						throw new HttpStatusException(response.code(), response.message(),
								response.headers().toMultimap(), response.body()==null ? null : response.body().string());
					}
					return response.body()==null ? "" : response.body().string();
				}
			}));
		} catch (ServiceException e) {
			throw new IOException(serviceName + " not available: " + e.getMessage(), e);
		}
	}

	/**
	 * The response of the Global Names parser for a name string.  The request URL is the one this class has
	 * always used (the name string encoded with URLEncoder), so that parses do not change.
	 */
	private static String parserResponse(String nameString) throws IOException {
		String url = parserEndpoint + URLEncoder.encode(nameString, "utf-8");
		logger.debug(url);
		return get(PARSER_SERVICE_NAME, url);
	}

	/**
	 * Query GNI with a scientific name string and if a match is found, return the canonical name
	 * (name without authorship) for that scientific name from the matching authority.
	 *
	 * @param nameString to check against GNI
	 * @return the canonical portion of the name, or an empty string if no match.
	 * @throws java.io.IOException if there is an error with the service.
	 * @throws org.json.simple.parser.ParseException if unable to parse the returned json from the service.
	 */
	public static String obtainCanonicalName(String nameString) throws IOException, ParseException {
		String result = "";

		String requestResponse = parserResponse(nameString);

		if (requestResponse.length() > 0) {
			try {
				JSONArray results = (JSONArray) new JSONParser().parse(requestResponse);
				if (results!=null) {
					JSONObject match = (JSONObject) results.get(0);
					JSONObject canonical = (JSONObject) match.get("canonical");
					result = (String) canonical.get("full");
				}
			} catch (Exception e) {
				logger.debug(e.getMessage());
			}
		}

		return result;
	}

	/**
	 * Query GNI with a scientific name string and if a match is found, return the canonical name
	 * (name without authorship) for that scientific name from the matching authority.
	 *
	 * @param nameString to check against GNI
	 * @return a NameAuthorshipParse object containing the canonical portion of the name and the authorship portion
	 *   of the name.
	 * @throws java.io.IOException if there is an error with the service.
	 * @throws org.json.simple.parser.ParseException if unable to parse the returned json from the service.
	 */
	public static NameAuthorshipParse obtainNameAuthorParse(String nameString) throws IOException, ParseException {
		NameAuthorshipParse result = null;

		String requestResponse = parserResponse(nameString);

		logger.debug(requestResponse);

		if (requestResponse.length() > 0) {
			try {
				JSONArray results = (JSONArray) new JSONParser().parse(requestResponse);
				if (results!=null) {
					JSONObject match = (JSONObject) results.get(0);
					logger.debug(match.toJSONString());
					logger.debug(match.keySet());
					JSONObject canonical = (JSONObject) match.get("canonical");
					String canonicalForm = (String) canonical.get("full");
					String fullString = (String) match.get("verbatim");
					// NOTE: the authorship is what remains of the verbatim name string once the canonical
					// form is removed, which is not the parsed authorship when the canonical form is not a
					// substring of the verbatim string (e.g. with a subgenus).  Kept, as the BDQ tests depend on it.
					result = new NameAuthorshipParse();
					result.setNameWithoutAuthorship(canonicalForm);
					result.setAuthorship(fullString.replace(canonicalForm, "").trim());
					result.setNameWithAuthorship(fullString);
				}
			} catch (Exception e) {
				logger.debug(e.getMessage());
			}
		}

		return result;
	}

	/**
	 * One result of the Global Names verifier: a name in one data source that matches a name string.
	 */
	public static class Verification {
		private final String matchType;
		private final int dataSourceId;
		private final String dataSourceTitle;
		private final String recordId;
		private final String outlink;
		private final String matchedName;
		private final String matchedCanonicalSimple;
		private final String matchedCanonicalFull;
		private final String currentName;
		private final String currentCanonicalSimple;
		private final String taxonomicStatus;
		private final boolean synonym;
		private final int editDistance;
		private final String classificationPath;
		private final String classificationRanks;

		Verification(JSONObject result) {
			this.matchType = text(result.get("matchType"));
			Object id = result.get("dataSourceId");
			this.dataSourceId = id instanceof Number ? ((Number)id).intValue() : -1;
			this.dataSourceTitle = text(result.get("dataSourceTitleShort"));
			this.recordId = text(result.get("recordId"));
			this.outlink = text(result.get("outlink"));
			this.matchedName = text(result.get("matchedName"));
			this.matchedCanonicalSimple = text(result.get("matchedCanonicalSimple"));
			this.matchedCanonicalFull = text(result.get("matchedCanonicalFull"));
			this.currentName = text(result.get("currentName"));
			this.currentCanonicalSimple = text(result.get("currentCanonicalSimple"));
			this.taxonomicStatus = text(result.get("taxonomicStatus"));
			this.synonym = Boolean.TRUE.equals(result.get("isSynonym"));
			Object distance = result.get("editDistance");
			this.editDistance = distance instanceof Number ? ((Number)distance).intValue() : 0;
			this.classificationPath = text(result.get("classificationPath"));
			this.classificationRanks = text(result.get("classificationRanks"));
		}

		/** @return Exact, Fuzzy, PartialExact, PartialFuzzy, ... (see the verifier's documentation) */
		public String getMatchType() { return matchType; }
		/** @return the Global Names id of the data source, e.g. {@link GNIService#DATA_SOURCE_IPNI} */
		public int getDataSourceId() { return dataSourceId; }
		/** @return the short title of the data source */
		public String getDataSourceTitle() { return dataSourceTitle; }
		/** @return the identifier of the record in the data source */
		public String getRecordId() { return recordId; }
		/** @return a link to the record in the data source, or an empty string */
		public String getOutlink() { return outlink; }
		/** @return the matched name, with authorship */
		public String getMatchedName() { return matchedName; }
		/** @return the canonical form of the matched name, without rank markers */
		public String getMatchedCanonicalSimple() { return matchedCanonicalSimple; }
		/** @return the canonical form of the matched name, with rank markers */
		public String getMatchedCanonicalFull() { return matchedCanonicalFull; }
		/**
		 * @return the authorship of the matched name: what follows its full canonical form,
		 *   or an empty string.
		 */
		public String getMatchedAuthorship() {
			return authorshipOf(matchedName, matchedCanonicalFull.isEmpty() ? matchedCanonicalSimple : matchedCanonicalFull);
		}
		/** @return the name currently used for the taxon, with authorship */
		public String getCurrentName() { return currentName; }
		/** @return the canonical form of the name currently used for the taxon */
		public String getCurrentCanonicalSimple() { return currentCanonicalSimple; }
		/** @return the taxonomic status given by the data source, e.g. Accepted, Synonym */
		public String getTaxonomicStatus() { return taxonomicStatus; }
		/** @return true if the data source treats the matched name as a synonym */
		public boolean isSynonym() { return synonym; }
		/** @return the edit distance of a fuzzy match */
		public int getEditDistance() { return editDistance; }
		/** @return true if the canonical form matched exactly */
		public boolean isExact() { return MATCH_EXACT.equals(matchType); }
		/** @return true if the canonical form matched fuzzily */
		public boolean isFuzzy() { return MATCH_FUZZY.equals(matchType); }

		/**
		 * @param rank a rank, e.g. kingdom
		 * @return the name at that rank in the classification of the data source, or an empty string
		 */
		public String getClassificationAt(String rank) {
			if (classificationPath.isEmpty() || classificationRanks.isEmpty()) {
				return "";
			}
			String[] names = classificationPath.split("\\|");
			String[] ranks = classificationRanks.split("\\|");
			for (int i = 0; i < ranks.length && i < names.length; i++) {
				if (ranks[i].equalsIgnoreCase(rank)) {
					return names[i];
				}
			}
			return "";
		}

		private static String authorshipOf(String name, String canonical) {
			if (canonical.length() > 0 && name.startsWith(canonical)) {
				return name.substring(canonical.length()).trim();
			}
			return "";
		}
	}

	/**
	 * Find a name string in data sources held by the Global Names verifier.
	 *
	 * @param nameString the name, with or without authorship
	 * @param dataSourceIds the Global Names ids of the data sources to search, e.g. {@link #DATA_SOURCE_IPNI};
	 *   an empty list searches all of them
	 * @param allMatches true for all the matches in each data source, false for the best match in each
	 * @return the matches, in the order the verifier gives them, empty if there are none
	 * @throws IOException if the verifier cannot be queried, or its response not read
	 */
	public static List<Verification> verify(String nameString, List<Integer> dataSourceIds, boolean allMatches) throws IOException {
		List<Verification> result = new ArrayList<Verification>();
		if (nameString==null || nameString.trim().isEmpty()) {
			return result;
		}
		StringBuilder url = new StringBuilder(VERIFIER_ENDPOINT);
		url.append(URLEncoder.encode(nameString.trim(), "utf-8").replace("+", "%20"));
		List<String> parameters = new ArrayList<String>();
		if (dataSourceIds!=null && !dataSourceIds.isEmpty()) {
			StringBuilder sources = new StringBuilder();
			for (Integer id : dataSourceIds) {
				if (sources.length()>0) { sources.append("|"); }
				sources.append(id);
			}
			parameters.add("data_sources=" + URLEncoder.encode(sources.toString(), "utf-8"));
		}
		if (allMatches) {
			parameters.add("all_matches=true");
		}
		if (!parameters.isEmpty()) {
			url.append("?").append(String.join("&", parameters));
		}
		String body = get(VERIFIER_SERVICE_NAME, url.toString());
		try {
			Object parsed = new JSONParser().parse(body);
			if (!(parsed instanceof JSONObject) || !(((JSONObject)parsed).get("names") instanceof JSONArray)) {
				throw new IOException("Unexpected response from the Global Names verifier for [" + nameString + "]");
			}
			for (Object name : (JSONArray)((JSONObject)parsed).get("names")) {
				if (!(name instanceof JSONObject)) { continue; }
				Object results = ((JSONObject)name).get("results");
				if (results instanceof JSONArray) {
					for (Object aResult : (JSONArray)results) {
						if (aResult instanceof JSONObject) {
							result.add(new Verification((JSONObject)aResult));
						}
					}
				} else if (((JSONObject)name).get("bestResult") instanceof JSONObject) {
					result.add(new Verification((JSONObject)((JSONObject)name).get("bestResult")));
				}
			}
		} catch (ParseException e) {
			throw new IOException("Not JSON from the Global Names verifier: " + e.getMessage(), e);
		}
		return result;
	}

	/**
	 * Find a name string in one data source held by the Global Names verifier.
	 *
	 * @param nameString the name, with or without authorship
	 * @param dataSourceId the Global Names id of the data source, e.g. {@link #DATA_SOURCE_IPNI}
	 * @return all the matches in the data source, empty if there are none
	 * @throws IOException if the verifier cannot be queried, or its response not read
	 */
	public static List<Verification> verify(String nameString, int dataSourceId) throws IOException {
		return verify(nameString, Collections.singletonList(dataSourceId), true);
	}

	private static String text(Object value) {
		return value==null ? "" : value.toString().trim();
	}

	/** Clear cached responses (for tests). */
	public static void clearCaches() {
		RESPONSE_CACHE.clear();
	}
}
