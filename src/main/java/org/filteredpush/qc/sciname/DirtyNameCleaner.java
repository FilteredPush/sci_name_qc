/**
 * DirtyNameCleaner.java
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
package org.filteredpush.qc.sciname;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.gbif.nameparser.NameParserGBIF;
import org.gbif.nameparser.api.NameParser;
import org.gbif.nameparser.api.ParsedName;
import org.gbif.nameparser.api.Rank;

/**
 * Cleans up dirty scientific name strings (as transcribed from historical catalogs and ledgers) before
 * they are looked up by the command line batch lookup ({@link BatchRunner}, -f with --dirty).
 *
 * <p>Used only by the command line batch lookup: the BDQ Test implementations
 * ({@link DwCSciNameDQ}) and the name services do not use it, and their behavior is not changed by it.</p>
 *
 * <p>Cleanup is offline, without any service lookup:</p>
 * <ul>
 *   <li>annotations are removed and noted: Discarded, [struck: ...], [illegible];</li>
 *   <li>quotes, uncertainty marks ([?], (?), [?, ?, !), qualifiers (cf., aff., sp., spp., indet.),
 *   dashes standing for an omitted part, unbalanced brackets and stray punctuation are removed;</li>
 *   <li>ligatures (Æ, æ, Œ, œ) are expanded and diacritics removed from the name (not the authorship);</li>
 *   <li>a name in all capitals or all lower case is recased (Genus epithet);</li>
 *   <li>a capitalized specific epithet, as in historical patronyms (Gallinago Wilsoni Bon.), is lower cased;</li>
 *   <li>the authorship is separated from the name with the GBIF name parser, unless the input
 *   has an authorship of its own;</li>
 *   <li>strings that are not scientific names (Discarded, Blank, 3 Swallows), probable vernacular names
 *   (Long-legged Duck, Small Birds, Wilson's Snipe) and epithets without a genus (tristis Cab.)
 *   are marked not to be looked up.</li>
 * </ul>
 * <p>Where a string can be read more than one way, the other readings are given, in order, as
 * alternatives, to be looked up if the first reading is not found: the string as given with a capitalized
 * second word as an authorship (Palumbus Kaup), a second name in the same cell (Chrysomitris tristis Bon.
 * Passerella iliaca), a second epithet (Podiceps Holbolli Reinh. griseigena Bodd.), either of two genera
 * (Agelaius Scolecophagus cyanocephalus), and genus and epithet transposed (Pavonina Balearica).</p>
 *
 * @author mole
 */
public class DirtyNameCleaner {

	private static final Log logger = LogFactory.getLog(DirtyNameCleaner.class);

	/** Strings that, alone, mean the record has no scientific name. */
	private static final Set<String> NOT_NAMES = new HashSet<String>(Arrays.asList(
			"discarded", "destroyed", "lost", "missing", "unknown", "unidentified", "indet", "indeterminate",
			"none", "no name", "noname", "not identified", "unnamed", "empty", "blank", "na", "n/a", "null",
			"various", "mixed", "misc", "miscellaneous", "see notes", "see note", "label missing", "no label",
			"illegible", "ditto", "do", "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "sept",
			"oct", "nov", "dec"));

	/** English words that mark a string as a vernacular name or a description, not a scientific name. */
	private static final Set<String> ENGLISH_WORDS = new HashSet<String>(Arrays.asList(
			"bird", "birds", "small", "large", "big", "little", "sea", "several", "some", "species", "of", "the",
			"and", "or", "with", "specimen", "specimens", "skin", "skins", "egg", "eggs", "nest", "young", "adult",
			"male", "female", "mr", "mrs", "dr", "duck", "ducks", "hawk", "owl", "gull", "tern", "jay", "sparrow",
			"sparrows", "warbler", "warblers", "swallow", "swallows", "finch", "finches", "thrush", "goose",
			"geese", "snipe", "heron", "plover", "woodpecker", "wren", "unknown", "illegible", "gallinaceous",
			"passerine", "passerines", "eagle", "eagles", "kingfisher", "loon", "vulture", "albatross", "hornbill",
			"parrot", "owls", "hawks", "gulls", "dove", "doves", "turkey", "domestic", "moa", "goshawk", "poor",
			"burrowing", "label", "on", "no"));

	/** Lower case words that belong to an authorship, not to a name. */
	private static final Set<String> AUTHOR_PARTICLES = new HashSet<String>(Arrays.asList(
			"de", "van", "von", "der", "den", "du", "la", "le", "da", "di", "ex", "et", "in", "and", "y", "zu", "ter"));

	/** Annotations that a name was struck through: [struck: Dafila acuta]. */
	private static final Pattern STRUCK = Pattern.compile("(?i)\\[\\s*(struck( through| out)?|crossed out|deleted)\\s*:?\\s*([^\\]]*)\\]?");

	/** Illegible words: [illegible], [illeg.]. */
	private static final Pattern ILLEGIBLE = Pattern.compile("(?i)\\[?\\s*\\billeg(ible|\\.)?(?![a-z])\\s*\\??\\s*\\]?");

	/** Life stage and sex annotations: (juv.), juv., (ad.), imm., ♂, ♀. */
	private static final Pattern LIFE_STAGE = Pattern.compile(
			"(?i)[\\[(]\\s*(juv|imm|ad|adult|young|pull|male|female)\\.?\\s*[\\])]|(?<=^|\\s)(juv|imm|pull)\\.(?=\\s|$)|[\\u2642\\u2640]");

	/** Discarded, as a word anywhere in the string. */
	private static final Pattern DISCARDED = Pattern.compile("(?i)(?<=^|[\\s\\[(])discarded\\b[.:;,]?");

	/** Qualifiers that are not part of a name, removed wherever they occur as words or in brackets. */
	private static final Pattern QUALIFIERS = Pattern.compile(
			"(?i)(?<=^|\\s|[\\[(])(cf[.:]?|aff[.:]?|sp[.:]?\\s*nov\\.?|n\\.\\s*sp\\.?|nov\\.\\s*sp\\.?|spp[.:]?|sp[.:]?|indet\\.?|ssp\\.?\\s*indet\\.?)(?=\\s|$|[\\])])");

	/** Uncertainty marks: [?], (?), [?, [!], ?, ! */
	private static final Pattern UNCERTAINTY = Pattern.compile("[\\[(]\\s*[?!]+(\\s*[?!]+)*\\s*[\\])]?|[?!]");

	/** A dash standing for an omitted part: Anthus —, Palumbus — Kaup. */
	private static final Pattern DASH = Pattern.compile("(?<=^|\\s)[\\u2014\\u2013\\u2012\\u2015-]+(?=\\s|$)");

	/** Brackets left empty, or holding only punctuation, after cleanup. */
	private static final Pattern EMPTY_BRACKETS = Pattern.compile("[\\[(]\\s*[.,;:\\-]*\\s*[\\])]");

	/** Quote characters, straight and typographic. */
	private static final String QUOTES = "\"'`‘’‚‛“”„‟«»";

	/**
	 * Latin endings of specific epithets, used to tell a capitalized epithet (Wilsoni, Bonapartii,
	 * Blackburniae, Americana) from an author (Gray, Leach, Baird, Meyer) after a specific epithet.
	 */
	private static final Pattern LATIN_EPITHET = Pattern.compile(
			"(?i)[a-z]{2,}(i|ae|orum|arum|us|a|um|is|ensis|ense|oides|ix|ax|ops)");

	/** Catalog or checklist numbers and cross references: (636), (648a), (592.1), (See no 27140). */
	private static final Pattern NUMBERS = Pattern.compile("(?i)[\\[(]\\s*(\\d+(\\.\\d+)?[a-z]?|see\\b[^)\\]]*)\\s*[\\])]");

	/** An annotation in brackets before the name: (Plautus on label) Alca impennis, [=Coragyps atratus] Neophron. */
	private static final Pattern LEADING_ANNOTATION = Pattern.compile("^[\\[(]\\s*(=?)\\s*([^\\])]*)[\\])]\\s*(?=\\p{L})");

	/** A parenthesized lower case word after the name: an alternative epithet, (megarhyncha). */
	private static final Pattern PARENTHETICAL_EPITHET = Pattern.compile("\\(\\s*([a-z][a-z\\-]+)\\s*\\)");

	/** A vernacular name joined to a scientific name by a dash: Domestic Turkey-Meleagris gallopavo, Moa - Dinornis. */
	private static final Pattern VERNACULAR_DASH = Pattern.compile(
			"^(.+?)(?:\\s+[-\\u2014\\u2013]+\\s+|-(?=[A-Z]))([A-Z][a-z]+(?:\\s[a-z][a-z\\-]+)*)$");

	/** A word that can be a genus (or a uninomial). */
	private static final Pattern GENUS = Pattern.compile("[A-Z][a-z]+");

	/** A lower case word that can be an epithet. */
	private static final Pattern EPITHET = Pattern.compile("[a-z][a-z\\-]+");

	/** The description of the reading of a capitalized second word as an authorship. */
	static final String AS_GIVEN = "as given, the capitalized word an authorship";

	/** A reading of the input as a name and an authorship, to look up. */
	public static class Reading {
		private final String scientificName;
		private final String authorship;
		private final String description;

		Reading(String scientificName, String authorship, String description) {
			this.scientificName = scientificName;
			this.authorship = authorship == null ? "" : authorship;
			this.description = description;
		}
		/** @return the name, without authorship */
		public String getScientificName() { return scientificName; }
		/** @return the authorship, possibly empty */
		public String getAuthorship() { return authorship; }
		/** @return what this reading is, for a note */
		public String getDescription() { return description; }
		/**
		 * @return true if a match on this reading counts only if the authorship is not dissimilar: the
		 *   reading of a capitalized second word as an authorship (Palumbus Kaup, not Gallinago Wilsoni)
		 */
		public boolean isAuthorshipMustAgree() { return description.startsWith(AS_GIVEN); }
		@Override
		public String toString() {
			return "[" + scientificName + "]" + (authorship.isEmpty() ? "" : " [" + authorship + "]");
		}
	}

	/**
	 * The result of cleaning a name: the name and authorship to look up, alternative readings to try
	 * in order if the first is not found, notes on what was done, and whether to look the name up at all.
	 */
	public static class CleanedName {
		private final String inputScientificName;
		private final String inputAuthorship;
		private String scientificName = "";
		private String authorship = "";
		private final List<Reading> alternatives = new ArrayList<Reading>();
		private boolean lookup = true;
		private boolean vernacular = false;
		private final List<String> notes = new ArrayList<String>();

		CleanedName(String inputScientificName, String inputAuthorship) {
			this.inputScientificName = inputScientificName == null ? "" : inputScientificName;
			this.inputAuthorship = inputAuthorship == null ? "" : inputAuthorship;
		}

		/** @return the scientificName as given in the input */
		public String getInputScientificName() { return inputScientificName; }
		/** @return the authorship as given in the input */
		public String getInputAuthorship() { return inputAuthorship; }
		/** @return the cleaned name, without authorship */
		public String getScientificName() { return scientificName; }
		/** @return the cleaned authorship, given or parsed out of the name, possibly empty */
		public String getAuthorship() { return authorship; }
		/** @return other readings of the input, in the order to look them up if the first is not found */
		public List<Reading> getAlternatives() { return Collections.unmodifiableList(alternatives); }
		/** @return true if the name should be looked up, false if it is not a scientific name */
		public boolean isLookup() { return lookup; }
		/** @return true if the name is not looked up because it is probably a vernacular name or a description */
		public boolean isProbableVernacular() { return vernacular; }
		/** @return the notes on the cleanup, in order */
		public List<String> getNotes() { return Collections.unmodifiableList(notes); }
		/** @return the notes on the cleanup, joined with "; " */
		public String getNotesAsString() { return String.join("; ", notes); }
		/** @return true if cleanup changed the name or the authorship */
		public boolean isChanged() {
			return !scientificName.equals(inputScientificName.trim()) || !authorship.equals(inputAuthorship.trim());
		}

		/** Note that a probable vernacular name was looked up as one after all (with -s COL_RETRY). */
		void lookedUpAsVernacular() {
			for (int i = 0; i < notes.size(); i++) {
				if (notes.get(i).endsWith(", not looked up")) {
					notes.set(i, notes.get(i).replace(", not looked up", ", looked up as a vernacular name"));
				}
			}
		}

		void addNote(String note) {
			if (!notes.contains(note)) { notes.add(note); }
		}

		private void addAlternative(String name, String givenAuthorship, String description) {
			Reading reading = read(name, givenAuthorship, description);
			if (!reading.getScientificName().isEmpty() && !reading.getScientificName().equals(scientificName)) {
				for (Reading existing : alternatives) {
					if (existing.getScientificName().equals(reading.getScientificName())
							&& existing.getAuthorship().equals(reading.getAuthorship())) {
						return;
					}
				}
				alternatives.add(reading);
			}
		}

		private void notLookedUp(String name, String givenAuthorship, String note) {
			scientificName = name;
			authorship = givenAuthorship;
			lookup = false;
			addNote(note);
		}
	}

	private DirtyNameCleaner() { }

	/**
	 * Clean a scientific name and authorship for lookup.
	 *
	 * @param scientificName the scientific name as given, possibly with authorship, annotations,
	 *   punctuation, uncertainty marks, ligatures and capitalized epithets
	 * @param authorship the authorship as given, possibly empty
	 * @return the cleaned name, never null
	 */
	public static CleanedName clean(String scientificName, String authorship) {
		CleanedName result = new CleanedName(scientificName, authorship);

		String givenAuthorship = cleanAuthorship(result.getInputAuthorship());
		if (!givenAuthorship.equals(result.getInputAuthorship().trim())) {
			result.addNote("authorship cleaned");
		}

		String name = Normalizer.normalize(result.getInputScientificName(), Normalizer.Form.NFC);
		name = name.replace(' ', ' ').trim();

		// A possessive (Wilson's Snipe), checked before the quotes are removed
		boolean possessive = name.matches(".*\\p{L}['’]s(\\s.*|$)");

		// Annotations
		Matcher struck = STRUCK.matcher(name);
		if (struck.find()) {
			name = struck.replaceAll(" $3 ");
			result.addNote("marked struck through");
		}
		String legible = ILLEGIBLE.matcher(name).replaceAll(" ");
		if (!legible.equals(name)) {
			name = legible;
			result.addNote("illegible words removed");
		}
		String undiscarded = DISCARDED.matcher(name).replaceAll(" ");
		if (!undiscarded.equals(name)) {
			name = undiscarded;
			result.addNote("marked discarded");
		}

		String unstaged = LIFE_STAGE.matcher(name).replaceAll(" ");
		if (!unstaged.equals(name)) {
			name = unstaged;
			result.addNote("life stage or sex removed");
		}

		// Quotes, but not an apostrophe within a word (D'Orbignii, R'bts)
		String unquoted = stripQuotes(name);
		if (!unquoted.equals(name.trim())) {
			name = unquoted;
			result.addNote("quotes removed");
		}

		// Uncertainty marks, qualifiers, dashes
		String unmarked = UNCERTAINTY.matcher(name).replaceAll(" ");
		if (!unmarked.equals(name)) {
			name = unmarked;
			result.addNote("uncertainty marks removed");
		}
		String unqualified = QUALIFIERS.matcher(name).replaceAll(" ");
		if (!unqualified.equals(name)) {
			name = unqualified;
			result.addNote("qualifiers (cf., aff., sp., ...) removed");
		}
		String unnumbered = NUMBERS.matcher(name).replaceAll(" ");
		if (!unnumbered.equals(name)) {
			name = unnumbered;
			result.addNote("catalog number or cross reference removed");
		}
		String equatedName = null;
		Matcher leading = LEADING_ANNOTATION.matcher(name.trim());
		if (leading.find()) {
			if ("=".equals(leading.group(1))) {
				equatedName = leading.group(2).trim();
			}
			result.addNote("annotation [" + leading.group(0).trim() + "] removed");
			name = name.trim().substring(leading.end());
		}
		// parentheses holding English words: (Unalaska Sparrow), (No)
		Matcher parenthetical = Pattern.compile("\\(([^()]*)\\)").matcher(name);
		StringBuffer withoutVernacular = new StringBuffer();
		while (parenthetical.find()) {
			boolean english = false;
			for (String word : parenthetical.group(1).trim().split("[\\s\\-]+")) {
				english = english || ENGLISH_WORDS.contains(word.toLowerCase(Locale.ROOT).replaceAll("[.,;:]$", ""));
			}
			if (english) {
				result.addNote("annotation (" + parenthetical.group(1).trim() + ") removed");
			}
			parenthetical.appendReplacement(withoutVernacular, english ? " " : Matcher.quoteReplacement(parenthetical.group(0)));
		}
		parenthetical.appendTail(withoutVernacular);
		name = withoutVernacular.toString();
		String alternativeEpithet = null;
		Matcher epithetInParentheses = PARENTHETICAL_EPITHET.matcher(name);
		if (epithetInParentheses.find() && epithetInParentheses.start() > 0) {
			alternativeEpithet = epithetInParentheses.group(1);
			name = name.substring(0, epithetInParentheses.start()) + " " + name.substring(epithetInParentheses.end());
			result.addNote("alternative epithet (" + alternativeEpithet + ") set aside");
		}
		// a comma between epithets: Spizella socialis, arizonae
		name = name.replaceAll("(\\p{Ll}),\\s*(\\p{Ll})", "$1 $2");
		Matcher vernacularDash = VERNACULAR_DASH.matcher(name.trim());
		if (vernacularDash.matches()) {
			String left = vernacularDash.group(1);
			boolean english = false;
			for (String word : left.trim().split("[\\s\\-]+")) {
				english = english || ENGLISH_WORDS.contains(word.toLowerCase(Locale.ROOT));
			}
			if (english) {
				name = vernacularDash.group(2);
				result.addNote("vernacular name [" + left.trim() + "] removed");
			}
		}
		String undashed = DASH.matcher(name).replaceAll(" ");
		if (!undashed.equals(name)) {
			name = undashed;
			result.addNote("dash removed");
		}
		name = EMPTY_BRACKETS.matcher(name).replaceAll(" ");
		name = removeUnbalancedBrackets(name);
		name = EMPTY_BRACKETS.matcher(name).replaceAll(" ");
		name = name.replaceAll("\\s+", " ").replaceAll(" ([.,;:\\])])", "$1").replaceAll("([\\[(]) ", "$1").trim();
		name = name.replaceAll("\\)\\.$", ")");
		name = trimPunctuation(name);
		if (name.startsWith("(") && name.endsWith(")") && name.indexOf(')') == name.length() - 1) {
			name = name.substring(1, name.length() - 1).trim();
		}

		if (name.isEmpty()) {
			result.notLookedUp("", givenAuthorship, "no name");
			return result;
		}

		// Not a name at all
		if (NOT_NAMES.contains(name.toLowerCase(Locale.ROOT).replaceAll("[.]$", ""))) {
			result.notLookedUp(name, givenAuthorship, "not a scientific name");
			return result;
		}
		if (name.matches("^\\d.*")) {
			result.notLookedUp(name, givenAuthorship, "not a scientific name (begins with a number)");
			return result;
		}

		// Ligatures, here before the checks of word forms, so that Ægiothus looks like a genus.
		String expanded = expandLigatures(name);
		if (!expanded.equals(name)) {
			name = expanded;
			result.addNote("ligatures expanded");
		}

		String[] tokens = name.split(" ");

		// Vernacular names and descriptions
		String vernacularReason = possessive ? "possessive" : vernacularReason(tokens);
		if (vernacularReason != null) {
			result.notLookedUp(name, givenAuthorship, "probable vernacular name or description (" + vernacularReason + "), not looked up");
			result.vernacular = true;
			return result;
		}

		// Case: all capitals, or all lower case
		boolean allCapitals = name.equals(name.toUpperCase(Locale.ROOT)) && name.matches(".*[A-Z]{2,}.*");
		if (allCapitals) {
			tokens[0] = capitalize(tokens[0]);
			for (int i = 1; i < tokens.length; i++) {
				tokens[i] = tokens[i].toLowerCase(Locale.ROOT);
			}
			result.addNote("case corrected");
		} else if (tokens[0].matches("[a-z]{2,}")) {
			if (tokens.length >= 2 && EPITHET.matcher(tokens[1]).matches() && !AUTHOR_PARTICLES.contains(tokens[1])) {
				tokens[0] = capitalize(tokens[0]);
				result.addNote("case corrected");
			} else {
				// an epithet with no genus (the genus omitted as a ditto): tristis Cab., arctica
				result.notLookedUp(name, givenAuthorship, "epithet without a genus, not looked up");
				return result;
			}
		}
		if (!GENUS.matcher(tokens[0]).matches()) {
			logger.debug("First word is not a genus: " + tokens[0]);
		}

		// Epithets written as two words or hyphenated (ICZN Art. 32.5.2.4.3): novae hollandiae, novae-hollandiae
		List<String> joined = new ArrayList<String>();
		for (int i = 0; i < tokens.length; i++) {
			String token = tokens[i];
			if (i >= 1 && token.matches("(novae|novi|novum|sancti|sanctae)") && i + 1 < tokens.length && tokens[i + 1].matches("[a-z]{3,}")) {
				token = token + tokens[++i];
				result.addNote("epithet joined: " + token);
			} else if (i >= 1 && token.matches("[a-z]{2,}-[a-z]{2,}")) {
				token = token.replace("-", "");
				result.addNote("hyphen removed from epithet: " + token);
			}
			joined.add(token);
		}
		tokens = joined.toArray(new String[joined.size()]);

		// A truncated epithet: Gambetta melan.
		if (tokens.length >= 2 && tokens[1].matches("[a-z]{2,6}\\.") && (tokens.length == 2 || !EPITHET.matcher(tokens[2]).matches())) {
			result.addNote("truncated epithet [" + tokens[1] + "] dropped");
			List<String> list = new ArrayList<String>(Arrays.asList(tokens));
			list.remove(1);
			tokens = list.toArray(new String[list.size()]);
		}

		// An abbreviated species epithet before a subspecies: Dendragapus o. obscurus, Larus a. smithsonianus
		if (tokens.length >= 3 && GENUS.matcher(tokens[0]).matches() && tokens[1].matches("[a-z]\\.?")
				&& EPITHET.matcher(tokens[2]).matches()) {
			String letter = tokens[1].substring(0, 1);
			List<String> list = new ArrayList<String>(Arrays.asList(tokens));
			if (tokens[2].startsWith(letter)) {
				list.set(1, tokens[2]);
				result.addNote("abbreviated species epithet [" + tokens[1] + "] expanded to [" + tokens[2] + "]");
			} else {
				list.remove(1);
				result.addNote("abbreviated species epithet [" + tokens[1] + "] dropped");
			}
			tokens = list.toArray(new String[list.size()]);
		}

		// A genus split in transcription: Aj aia ajaja
		String joinedGenus = null;
		if (tokens.length >= 3 && tokens[0].matches("[A-Z][a-z]{0,2}") && tokens[1].matches("[a-z]{2,}")
				&& EPITHET.matcher(tokens[2]).matches()) {
			joinedGenus = tokens[0] + tokens[1] + " " + join(tokens, 2, tokens.length);
		}

		// More than one name in the cell: look up the first, keep the rest as alternatives.
		List<String> secondReadings = new ArrayList<String>();
		List<String> secondDescriptions = new ArrayList<String>();
		int split = -1;
		for (int i = 2; i + 1 < tokens.length && split < 0; i++) {
			if (GENUS.matcher(tokens[i]).matches() && EPITHET.matcher(tokens[i + 1]).matches()
					&& !AUTHOR_PARTICLES.contains(tokens[i + 1])
					&& EPITHET.matcher(tokens[i - 1]).matches() && !AUTHOR_PARTICLES.contains(tokens[i - 1])) {
				// Genus epithet [Author] Genus epithet
				split = i;
				secondReadings.add(join(tokens, i, tokens.length));
				secondDescriptions.add("second name in the cell");
			} else if (GENUS.matcher(tokens[i]).matches() && EPITHET.matcher(tokens[i + 1]).matches()
					&& !AUTHOR_PARTICLES.contains(tokens[i + 1]) && tokens[i - 1].endsWith(".")) {
				// Genus epithet Auth. Genus epithet
				split = i;
				secondReadings.add(join(tokens, i, tokens.length));
				secondDescriptions.add("second name in the cell");
			}
		}
		for (int i = 3; i < tokens.length && split < 0; i++) {
			if (EPITHET.matcher(tokens[i]).matches() && !AUTHOR_PARTICLES.contains(tokens[i])
					&& tokens[i - 1].matches("[A-Z][A-Za-z]*\\.") && !tokens[i - 2].equals("&")) {
				// Genus epithet Auth. epithet Auth.: a second epithet
				split = i;
				secondReadings.add(tokens[0] + " " + join(tokens, i, tokens.length));
				secondDescriptions.add("second epithet in the cell");
			}
		}
		if (split > 0) {
			tokens = Arrays.copyOfRange(tokens, 0, split);
			result.addNote("more than one name in the cell: " + secondReadings.get(0));
		}

		// Two genera: Agelaius Scolecophagus cyanocephalus (an older and a newer genus, or a subgenus
		// without parentheses)
		// or a capitalized epithet and a second epithet: Turdus Swainsonii fuscescens
		if (tokens.length >= 3 && GENUS.matcher(tokens[0]).matches() && GENUS.matcher(tokens[1]).matches()
				&& EPITHET.matcher(tokens[2]).matches() && !AUTHOR_PARTICLES.contains(tokens[2])) {
			secondReadings.add(0, join(tokens, 1, tokens.length));
			secondDescriptions.add(0, "the second of two genera");
			secondReadings.add(1, tokens[0] + " " + join(tokens, 2, tokens.length));
			secondDescriptions.add(1, "the first of two genera, or the second of two epithets");
			secondReadings.add(2, tokens[0] + " " + tokens[1].toLowerCase(Locale.ROOT));
			secondDescriptions.add(2, "the first of two epithets");
		}

		// Capitalized epithets (Gallinago Wilsoni Bon., Icterus Baltimore): lower case the second word,
		// and a following Latin looking third word, keeping the reading as given as an alternative
		// (a genus with its author: Palumbus Kaup).
		String asGiven = String.join(" ", tokens);
		boolean loweredEpithet = false;
		boolean capitalizedLatinSecond = false;
		String umlautReading = null;
		int umlautIndex = -1;
		if (tokens.length >= 2 && GENUS.matcher(tokens[0]).matches()) {
			int i = 1;
			if (tokens[i].startsWith("(") && tokens.length > 2) {
				i++;  // subgenus
			}
			String plain = removeDiacritics(tokens[i]);
			if (!plain.equals(tokens[i]) && plain.matches("[A-Z][a-z]+")) {
				// Holbölli: an umlaut in a name from German is written oe (ICZN Art. 32.5.2.1)
				umlautReading = tokens[i].replace("\u00E4", "ae").replace("\u00F6", "oe").replace("\u00FC", "ue").toLowerCase(Locale.ROOT);
				tokens[i] = plain;
			}
			if (tokens[i].matches("[A-Z][a-z]+(-[a-z]+)?|[A-Z]-[a-z]+|[A-Z]['\u2019][A-Z][a-z]+") && !followedByYear(tokens, i)) {
				umlautIndex = i;
				capitalizedLatinSecond = isCapitalizedEpithet(tokens[i]);
				// an apostrophe in an epithet is removed (ICZN Art. 32.5.2.3): D'Orbignii to dorbignii
				tokens[i] = tokens[i].replaceAll("['\u2019]", "").toLowerCase(Locale.ROOT);
				loweredEpithet = true;
				i++;
				if (i < tokens.length && isCapitalizedEpithet(tokens[i]) && !followedByYear(tokens, i)) {
					tokens[i] = tokens[i].toLowerCase(Locale.ROOT);
				}
			}
		}
		if (loweredEpithet) {
			result.addNote("capitalized epithet lower cased");
		}

		// The primary reading
		Reading primary = read(String.join(" ", tokens), givenAuthorship, "primary");
		result.scientificName = primary.getScientificName();
		result.authorship = primary.getAuthorship();
		String parsedAuthorship = parse(String.join(" ", tokens))[1];
		if (!SciNameUtils.isEmpty(parsedAuthorship)) {
			if (SciNameUtils.isEmpty(givenAuthorship)) {
				result.addNote("authorship parsed from name");
			} else {
				result.addNote("authorship [" + parsedAuthorship + "] in the name ignored, using the given authorship");
			}
		}
		if (!result.scientificName.equals(expandLigatures(parse(String.join(" ", tokens))[0]))) {
			result.addNote("diacritics removed");
		}

		// Alternatives, in order
		if (loweredEpithet) {
			result.addAlternative(asGiven, givenAuthorship, AS_GIVEN);
		}
		for (int i = 0; i < secondReadings.size(); i++) {
			result.addAlternative(lowerSecondWord(secondReadings.get(i)), givenAuthorship, secondDescriptions.get(i));
		}
		if (umlautReading != null && umlautIndex > 0 && !umlautReading.equals(tokens[umlautIndex])) {
			String[] umlaut = tokens.clone();
			umlaut[umlautIndex] = umlautReading;
			result.addAlternative(String.join(" ", umlaut), givenAuthorship, "umlaut written oe");
		}
		if (alternativeEpithet != null) {
			String[] other = tokens.clone();
			int last = 0;
			for (int i = 1; i < other.length; i++) {
				if (EPITHET.matcher(other[i]).matches() && !AUTHOR_PARTICLES.contains(other[i])) { last = i; }
			}
			if (last > 0) {
				other[last] = alternativeEpithet;
				result.addAlternative(join(other, 0, last + 1), givenAuthorship, "the alternative epithet");
			}
		}
		if (equatedName != null && !equatedName.isEmpty()) {
			result.addAlternative(equatedName, givenAuthorship, "the name given as equal");
		}
		if (joinedGenus != null) {
			result.addAlternative(joinedGenus, givenAuthorship, "genus split in two");
		}
		if (capitalizedLatinSecond && tokens.length == 2 && !tokens[1].matches(".*(i|ae)")) {
			result.addAlternative(capitalize(tokens[1]) + " " + tokens[0].toLowerCase(Locale.ROOT), givenAuthorship,
					"genus and epithet transposed");
		}
		return result;
	}

	/** Parse a reading into a name and authorship, the given authorship taking precedence. */
	private static Reading read(String name, String givenAuthorship, String description) {
		String[] parse = parse(name);
		String authorship = SciNameUtils.isEmpty(givenAuthorship) ? cleanAuthorship(parse[1]) : givenAuthorship;
		return new Reading(removeDiacritics(parse[0]), authorship, description);
	}

	/** Lower case a capitalized second word: Chroicocephalus Bonapartii to Chroicocephalus bonapartii. */
	private static String lowerSecondWord(String name) {
		String[] tokens = name.split(" ");
		if (tokens.length >= 2 && isCapitalizedEpithet(tokens[1])) {
			tokens[1] = tokens[1].toLowerCase(Locale.ROOT);
		}
		return String.join(" ", tokens);
	}

	/**
	 * Parse a name into the canonical name without authorship and the authorship, with the GBIF name parser
	 * (offline), falling back on the whole string as the name.
	 *
	 * @return the name and the authorship (possibly empty)
	 */
	private static String[] parse(String name) {
		String[] result = new String[] { name, "" };
		NameParser parser = new NameParserGBIF();
		try {
			ParsedName parsedName = parser.parse(name, Rank.UNRANKED, null);
			String canonical = parsedName.canonicalNameWithoutAuthorship();
			if (!SciNameUtils.isEmpty(canonical)) {
				result[0] = canonical;
				result[1] = parsedName.authorshipComplete() == null ? "" : parsedName.authorshipComplete();
			}
		} catch (Exception e) {
			logger.debug(e.getMessage());
		} finally {
			try {
				parser.close();
			} catch (Exception e) {
				logger.debug(e.getMessage());
			}
		}
		return result;
	}

	/**
	 * Why tokens look like a vernacular name or a description rather than a scientific name, or null if they do not.
	 */
	private static String vernacularReason(String[] tokens) {
		String first = tokens[0];
		if (first.matches("[A-Za-z]+(-[A-Za-z]+)+")) {
			return "hyphenated first word";
		}
		for (String token : tokens) {
			if (ENGLISH_WORDS.contains(token.toLowerCase(Locale.ROOT).replaceAll("[.,;:]$", ""))) {
				return "English word [" + token + "]";
			}
		}
		return null;
	}

	private static boolean isCapitalizedEpithet(String token) {
		return token.length() >= 3 && token.matches("[A-Z][a-z]+") && LATIN_EPITHET.matcher(token).matches();
	}

	/** True if the token at i is followed by a year: an author (Mergus Linnaeus, 1758), not an epithet. */
	private static boolean followedByYear(String[] tokens, int i) {
		return i + 1 < tokens.length && tokens[i + 1].matches("[,(]?\\d{4}[),.]?")
				|| tokens[i].endsWith(",");
	}

	/** Clean an authorship string: quotes, uncertainty marks, surrounding punctuation. */
	static String cleanAuthorship(String authorship) {
		if (authorship == null) {
			return "";
		}
		String result = Normalizer.normalize(authorship, Normalizer.Form.NFC).replace(' ', ' ');
		result = stripQuotes(result);
		result = UNCERTAINTY.matcher(result).replaceAll(" ");
		result = EMPTY_BRACKETS.matcher(result).replaceAll(" ");
		result = removeUnbalancedBrackets(result);
		result = result.replaceAll("\\s+", " ").replaceAll(" ([.,;:\\])])", "$1").trim();
		// keep a final period (an abbreviation) and parentheses (original combination)
		while (!result.isEmpty() && ",;:".indexOf(result.charAt(result.length() - 1)) >= 0) {
			result = result.substring(0, result.length() - 1).trim();
		}
		while (!result.isEmpty() && ",;:.".indexOf(result.charAt(0)) >= 0) {
			result = result.substring(1).trim();
		}
		return result;
	}

	/**
	 * Remove brackets that are not closed or not opened (ringvia[ to ringvia), and parentheses that are
	 * not opened; close a parenthesis left open at the end (Tinamus subcristatus (Cab. to (Cab.)).
	 */
	static String removeUnbalancedBrackets(String s) {
		String result = s.trim();
		int open = result.lastIndexOf('(');
		if (open >= 0 && result.indexOf(')', open) < 0 && open + 1 < result.length()
				&& result.substring(open + 1).matches("\\s*[A-Z].*")) {
			result = result.replaceAll("[\\s,;:]+$", "") + ")";
		}
		for (char[] pair : new char[][] { { '[', ']' }, { '(', ')' } }) {
			StringBuilder b = new StringBuilder();
			int depth = 0;
			// drop unopened closers
			for (char c : result.toCharArray()) {
				if (c == pair[0]) { depth++; }
				if (c == pair[1]) {
					if (depth == 0) { b.append(' '); continue; }
					depth--;
				}
				b.append(c);
			}
			// drop unclosed openers, from the end
			StringBuilder r = new StringBuilder(b.toString());
			for (int i = r.length() - 1; i >= 0 && depth > 0; i--) {
				if (r.charAt(i) == pair[0]) {
					r.setCharAt(i, ' ');
					depth--;
				}
			}
			result = r.toString();
		}
		return result;
	}

	/** Expand the ligatures Æ, æ, Œ, œ. */
	static String expandLigatures(String name) {
		return name.replace("Æ", "Ae").replace("æ", "ae").replace("Œ", "Oe").replace("œ", "oe");
	}

	/** Remove diacritics (ë to e, as ICZN Art. 32.5.2 requires and ChecklistBank names generally follow). */
	static String removeDiacritics(String name) {
		return Normalizer.normalize(expandLigatures(name), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
	}

	private static String capitalize(String word) {
		return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1).toLowerCase(Locale.ROOT);
	}

	private static String join(String[] tokens, int from, int to) {
		return String.join(" ", Arrays.copyOfRange(tokens, from, to));
	}

	/** Remove quote characters, except an apostrophe between two letters. */
	private static String stripQuotes(String s) {
		StringBuilder b = new StringBuilder();
		char[] chars = s.toCharArray();
		for (int i = 0; i < chars.length; i++) {
			char c = chars[i];
			boolean apostrophe = (c == '\'' || c == '\u2019') && i > 0 && i + 1 < chars.length
					&& Character.isLetter(chars[i - 1]) && Character.isLetter(chars[i + 1]);
			if (QUOTES.indexOf(c) < 0 || apostrophe) {
				b.append(c);
			}
		}
		return b.toString().trim();
	}

	/**
	 * Remove leading and trailing punctuation other than a closing parenthesis, and a final period
	 * unless it ends an abbreviated author (Linn., Bon.): Rallidae. and cyanocephalus. lose theirs.
	 */
	private static String trimPunctuation(String name) {
		String result = name;
		while (!result.isEmpty() && ",;:*#.-[".indexOf(result.charAt(0)) >= 0) {
			result = result.substring(1).trim();
		}
		while (!result.isEmpty() && ",;:*#-[".indexOf(result.charAt(result.length() - 1)) >= 0) {
			result = result.substring(0, result.length() - 1).trim();
		}
		if (result.endsWith(".")) {
			String[] tokens = result.split(" ");
			String last = tokens[tokens.length - 1];
			// a truncated epithet (melan.) keeps its period
			if (tokens.length == 1 || Character.isLowerCase(last.charAt(0)) && last.length() > 8) {
				result = result.substring(0, result.length() - 1).trim();
			}
		}
		return result;
	}
}
