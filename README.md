# sci_name_qc 
[![Maven Central](https://img.shields.io/maven-central/v/org.filteredpush/sci_name_qc)](https://central.sonatype.com/artifact/org.filteredpush/sci_name_qc)
[![Javadocs](https://javadoc.io/badge/org.filteredpush/sci_name_qc.svg)](https://javadoc.io/doc/org.filteredpush/sci_name_qc)

Data Quality library for dwc:scientificName and dwc:scientificNameAuthorship and related terms

Abstracted from the FilteredPush FP-KurationServices Scientific Name Service classes.

DOI: 10.5281/zenodo.7026712

[![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.7026712.svg)](https://doi.org/10.5281/zenodo.7026712)

This library provides a set of methods for validating information related to scientific names, expressed as Darwin Core terms.  It implements the TDWG Biodiversity Data Quality BDQ Standard tests for scientific names, and provides a set of utilities for comparing scientific name authorship strings. 

## Running these Tests on a data set

To run these Tests over a whole data set without writing code, use [bdq_workbench](https://github.com/FilteredPush/bdq_workbench). It reads a Darwin Core Archive or a Darwin Core Data Package, finds the Tests that a chosen BDQ Use Case calls for among the Test implementations it bundles (sci_name_qc's NAME Tests, together with those in event_date_qc, rec_occur_qc and geo_ref_qc), and runs them on each record: before amendment, then the Amendments, then again with the proposed amendments applied. It reports the results as HTML and Markdown with overview charts, as a spreadsheet (XLSX) with cells colored by outcome, and as RDF following the BDQ Standard.

Download the executable jar from the [latest bdq_workbench release](https://github.com/FilteredPush/bdq_workbench/releases/latest) (Java 17 or later), then:

```bash
java -jar bdq_workbench-<version>.jar                                  # desktop GUI: choose the data set and the Use Case
java -jar bdq_workbench-<version>.jar --help                            # options for running from the command line
```

To check the implementations against the BDQ Test validation data instead, use [bdqtestrunner](https://github.com/FilteredPush/bdqtestrunner).

## BDQ Standard Tests

sci_name_qc implements the following CORE Tests of the draft TDWG [BDQ Standard](https://bdq.tdwg.org/) ([review draft](https://bdq.tdwg.org/draft/)). Each links to its entry in the BDQ Quick Reference Guide.

**Validations**

- [VALIDATION_CLASSIFICATION_CONSISTENT](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_CLASSIFICATION_CONSISTENT)
- [VALIDATION_CLASS_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_CLASS_FOUND)
- [VALIDATION_FAMILY_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_FAMILY_FOUND)
- [VALIDATION_GENUS_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_GENUS_FOUND)
- [VALIDATION_KINGDOM_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_KINGDOM_FOUND)
- [VALIDATION_KINGDOM_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_KINGDOM_NOTEMPTY)
- [VALIDATION_NAMEPUBLISHEDINYEAR_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_NAMEPUBLISHEDINYEAR_NOTEMPTY)
- [VALIDATION_ORDER_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_ORDER_FOUND)
- [VALIDATION_PHYLUM_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_PHYLUM_FOUND)
- [VALIDATION_POLYNOMIAL_CONSISTENT](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_POLYNOMIAL_CONSISTENT)
- [VALIDATION_SCIENTIFICNAMEAUTHORSHIP_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_SCIENTIFICNAMEAUTHORSHIP_NOTEMPTY)
- [VALIDATION_SCIENTIFICNAMEID_COMPLETE](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_SCIENTIFICNAMEID_COMPLETE)
- [VALIDATION_SCIENTIFICNAMEID_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_SCIENTIFICNAMEID_NOTEMPTY)
- [VALIDATION_SCIENTIFICNAME_FOUND](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_SCIENTIFICNAME_FOUND)
- [VALIDATION_SCIENTIFICNAME_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_SCIENTIFICNAME_NOTEMPTY)
- [VALIDATION_TAXONRANK_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_TAXONRANK_NOTEMPTY)
- [VALIDATION_TAXONRANK_STANDARD](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_TAXONRANK_STANDARD)
- [VALIDATION_TAXON_NOTEMPTY](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_TAXON_NOTEMPTY)
- [VALIDATION_TAXON_UNAMBIGUOUS](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#VALIDATION_TAXON_UNAMBIGUOUS)

**Amendments**

- [AMENDMENT_SCIENTIFICNAMEID_FROM_TAXON](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#AMENDMENT_SCIENTIFICNAMEID_FROM_TAXON)
- [AMENDMENT_SCIENTIFICNAME_FROM_SCIENTIFICNAMEID](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#AMENDMENT_SCIENTIFICNAME_FROM_SCIENTIFICNAMEID)
- [AMENDMENT_TAXONRANK_STANDARDIZED](https://bdq.tdwg.org/draft/docs/terms/bdqtest/#AMENDMENT_TAXONRANK_STANDARDIZED)

### Supplementary Tests

These Tests are not in the BDQ Standard; each links to its tdwg/bdq issue.

**Validations**

- VALIDATION_CLASS_NOTEMPTY ([tdwg/bdq#213](https://github.com/tdwg/bdq/issues/213))
- VALIDATION_FAMILY_NOTEMPTY ([tdwg/bdq#215](https://github.com/tdwg/bdq/issues/215))
- VALIDATION_GENUS_NOTEMPTY ([tdwg/bdq#214](https://github.com/tdwg/bdq/issues/214))
- VALIDATION_HIGHERCLASSIFICATION_NOTEMPTY ([tdwg/bdq#229](https://github.com/tdwg/bdq/issues/229))
- VALIDATION_INFRASPECIFICEPITHET_NOTEMPTY ([tdwg/bdq#219](https://github.com/tdwg/bdq/issues/219))
- VALIDATION_NAMEPUBLISHEDINYEAR_INRANGE ([tdwg/bdq#64](https://github.com/tdwg/bdq/issues/64))
- VALIDATION_ORDER_NOTEMPTY ([tdwg/bdq#217](https://github.com/tdwg/bdq/issues/217))
- VALIDATION_PHYLUM_NOTEMPTY ([tdwg/bdq#218](https://github.com/tdwg/bdq/issues/218))
- VALIDATION_SPECIFICEPITHET_NOTEMPTY ([tdwg/bdq#220](https://github.com/tdwg/bdq/issues/220))
- VALIDATION_SUBTRIBE_FOUND ([tdwg/bdq#208](https://github.com/tdwg/bdq/issues/208))
- VALIDATION_SUPERFAMILY_FOUND ([tdwg/bdq#206](https://github.com/tdwg/bdq/issues/206))
- VALIDATION_TAXONID_COMPLETE ([tdwg/bdq#121](https://github.com/tdwg/bdq/issues/121))
- VALIDATION_TRIBE_FOUND ([tdwg/bdq#207](https://github.com/tdwg/bdq/issues/207))
- VALIDATION_TYPESTATUS_NOTEMPTY ([tdwg/bdq#246](https://github.com/tdwg/bdq/issues/246))
- VALIDATION_VERNACULARNAME_NOTEMPTY ([tdwg/bdq#254](https://github.com/tdwg/bdq/issues/254))

### Source authorities

The eleven Tests that look names up in a taxonomic source authority (VALIDATION_CLASSIFICATION_CONSISTENT,
VALIDATION_CLASS_FOUND, VALIDATION_FAMILY_FOUND, VALIDATION_GENUS_FOUND, VALIDATION_KINGDOM_FOUND,
VALIDATION_ORDER_FOUND, VALIDATION_PHYLUM_FOUND, VALIDATION_SCIENTIFICNAME_FOUND, VALIDATION_TAXON_UNAMBIGUOUS,
AMENDMENT_SCIENTIFICNAMEID_FROM_TAXON, and AMENDMENT_SCIENTIFICNAME_FROM_SCIENTIFICNAMEID) use, by default, the
latest release of the [Catalogue of Life](https://www.catalogueoflife.org/), looked up through the
[ChecklistBank API](https://api.checklistbank.org/).  The methods in DwCSciNameDQDefaults use this default; the methods
in DwCSciNameDQ take the bdqval:sourceAuthority as a parameter, which accepts:

- `CatalogOfLife:Latest` (the default), or `CatalogOfLife:{release}` for a specific release, where the release is a
  ChecklistBank dataset key (e.g. `CatalogOfLife:317005`) or release alias (e.g. `CatalogOfLife:COL25` for the Annual
  Checklist 2025).  `COL`, `Catalogue of Life`, `https://www.catalogueoflife.org/`, and ChecklistBank dataset IRIs
  (`https://api.checklistbank.org/dataset/3LR/` for the latest release, `https://api.checklistbank.org/dataset/{key}/`
  for a specific release) are also accepted.
- The GBIF Backbone Taxonomy, as `GBIF Backbone Taxonomy` or its DOI `https://doi.org/10.15468/39omei`, which was the
  default before version 1.3.1.
- `WoRMS` (World Register of Marine Species), `IRMNG` (Interim Register of Marine and Nonmarine Genera), and the
  checklists available through GBIF listed in the SciNameUtils `--service` help below (e.g. `GBIF_ITIS`).

Values of dwc:scientificNameID proposed from the Catalogue of Life are in the form `col:{id}` (e.g. `col:4QHKG`,
resolvable as https://identifiers.org/col:4QHKG).

The Supplementary Tests VALIDATION_SUPERFAMILY_FOUND, VALIDATION_TRIBE_FOUND, and VALIDATION_SUBTRIBE_FOUND still
default to the GBIF Backbone Taxonomy, and VALIDATION_TAXONRANK_STANDARD and AMENDMENT_TAXONRANK_STANDARDIZED use the
GBIF Vocabulary: Taxonomic Rank.

## Primitives

### AuthorNameComparator

Provides AuthorNameComparator, a small set of classes to make nomenclatural code and convention aware comparisons of scientific name authorship strings. Example use: 

     String authorship = "(J. C. Schmidt) Coker & Beers ex Pouzar: Fries";
     AuthorNameComparator comparator = AuthorNameComparator.authorNameComparatorFactory(authorship, null);
     // Botanical formulation is recognised, and comparator is an ICNafpAuthorNameComparator.
     String result = comparator.compare("(J. C. Schmidt) Coker & Beers ex Pouzar: Fries","(Schmidt) Coker & Beers ex Pouzar: Fr.").getMatchType();
     System.out.println(result);  // Same Author, but abbreviated differently J. C. Schmidt equated with Schmidt, Fries equated with Fr..
     result = comparator.compare("(J. C. Schmidt) Coker & Beers ex Pouzar: Fries","(Schmidt) Coker & Beers ex Pouzar; Fries").getMatchType();
     System.out.println(result);  // Authorship botanical parts tokenize differently, recognizes : to mark sanctioning author Fries isn't present.

Returns:

     Same Author, but abbreviated differently.
     Authorship botanical parts tokenize differently

Currently recognised comparisons: 

     public static final String MATCH_EXACT = "Exact Match";
     public static final String MATCH_ERROR = "Error in making comparison";
     public static final String MATCH_CONNECTFAILURE = "Error connecting to service";
     public static final String MATCH_FUZZY_SCINAME = "Fuzzy Match on Scientific Name";
     public static final String MATCH_DISSIMILAR = "Author Dissimilar";
     public static final String MATCH_STRONGDISSIMILAR = "Author Strongly Dissimilar";
     /**
      * Zoological, "Sowerby" in one case, Sowerby I, Sowerby II, or Sowerby III in the other,
      * specification of which of the Sowerby family was the author was added.
      */
     public static final String MATCH_SOWERBYEXACTYEAR = "Specifying Which Sowerby, Year Exact";
     /**
      * Zoological, L. may be abbreviation for Linnaeus or Lamarck.
      * Does not apply to Botany.
      */
     public static final String MATCH_L_EXACTYEAR = "Ambiguous L., Year Exact";
     /**
      * Zoological, L. may be abbreviation for Linnaeus or Lamarck.
      * Does not apply to Botany.
      */
     public static final String MATCH_L = "Ambiguous L.";
     public static final String MATCH_WEAKEXACTYEAR = "Slightly Similar Author, Year Exact";
     public static final String MATCH_SIMILAREXACTYEAR = "Similar Author, Year Exact";
     public static final String MATCH_SIMILARMISSINGYEAR = "Similar Author, Year Removed";
     public static final String MATCH_SIMILARADDSYEAR = "Similar Author, Year Added";
     public static final String MATCH_EXACTDIFFERENTYEAR = "Exact Author, Years Different";
     public static final String MATCH_EXACTMISSINGYEAR = "Exact Author, Year Removed";
     public static final String MATCH_EXACTADDSYEAR = "Exact Author, Year Added";
     public static final String MATCH_PARENTHESIESDIFFER = "Differ only in Parenthesies";
     public static final String MATCH_PARENYEARDIFFER = "Differ in Parenthesies and Year";
     public static final String MATCH_AUTHSIMILAR = "Author Similar";
     public static final String MATCH_ADDSAUTHOR = "Author Added";
     public static final String MATCH_MULTIPLE = "Multiple Matches:";
     /**
      * Botanical parenthetical, ex, sanctioning author bits are composed differently, without
      * regard to the similarity or difference of the individual bits.  e.g. "(x) y" is 
      * different from "x ex y" or (x) y ex z", but not different in this comparison from "(a) b".
      */
     public static final String MATCH_PARTSDIFFER = "Authorship botanical parts tokenize differently";
     /**
      * Authorship strings appear similar (parenthesies, botanical functional parts), but the differences
      * between the strings can be explained by differences in abbreviation or addition/removal of initials.
      */
     public static final String MATCH_SAMEBUTABBREVIATED = "Same Author, but abbreviated differently.";

### SciNameUtils

Limited command line access is provided to process a CSV file containing
taxon names, checking those names against a specified authority and asserting
matches of those names against the authority.

#### Command line usage

    $ java -jar sci_name_qc-{version}-{commit}-executable.jar --help
    usage: SciNameUtils
     -d,--dirty           With -f, clean up dirty names before lookup: remove
                          quotes, uncertainty marks ([?], ?), qualifiers (cf.,
                          sp.) and stray punctuation, expand ligatures (Æ to
                          Ae), lower case capitalized epithets (Gallinago
                          Wilsoni Bon.), separate authorship given in the
                          scientificName column, and do not look up non-names
                          (Discarded) or vernacular names (except with -s
                          COL_RETRY, which looks them up as vernacular names);
                          adds the columns inputScientificName,
                          inputAuthorship, cleanedScientificName,
                          cleanedAuthorship and cleaningNotes to the output.
                          Affects only this batch lookup, not the BDQ tests.
     -f,--file <arg>      Input csv file from which to lookup names.  Assumes
                          a csv file, first three columns being dbpk,
                          scientificName, authorship, (optionally: kingdom,
                          family), columns after the third are ignored.
     -h,--help            Print this message
     -o,--output <arg>    Output file into which to write results of lookup,
                          default output.csv
     -s,--service <arg>   Service to lookup names against  WoRMS, COL (the
                          latest release of the Catalogue of Life, through
                          ChecklistBank; CatalogOfLife:{release} for a
                          specific release, e.g. CatalogOfLife:COL25),
                          COL_EXTENDED (the latest extended release of the
                          Catalogue of Life, which adds names, including many
                          historical synonyms, from other sources: may be a
                          better choice for messy historical data), COL_RETRY
                          (for names not found in the latest release of the
                          Catalogue of Life, tries again: the extended
                          release, variants of the name, current names and
                          spellings of the name in other sources through
                          Global Names, vernacular names, then similar names;
                          slower, for messy historical data), GBIF_BACKBONE,
                          GBIF_ITIS, GBIF_FAUNA_EUROPAEA, GBIF_UKSI,
                          GBIF_IPNI, GBIF_INDEXFUNGORUM, GBIF_COL,
                          GBIF_PALEOBIOLOGYDB, IPNI (the International Plant
                          Names Index, through its API), or ZooBank (TODO:
                          WoRMS+ZooBank).
     -t,--test            Test connectivity with an example name

    Choosing a Catalogue of Life option: COL looks names up in the latest
    (base) release, as the BDQ tests do; use it for current, clean names.
    COL_EXTENDED looks them up in the latest extended release, which the
    Catalogue of Life web site searches, with many more historical synonyms,
    at some cost in data quality. COL_RETRY is for messy historical data: it
    uses the base release where it can, and only for names not found there
    tries the extended release, variant spellings, synonyms in other sources
    (through Global Names), vernacular names, and similar names, taking
    several seconds for each such name; run one at a time, as ChecklistBank
    limits requests. Use -d with dirty data (transcribed labels, ledgers).

    Reading the match column with COL_RETRY: Exact Match, Author ..., Multiple
    Matches: found as given in the base release; '...; in the extended release
    of COL' found only in the extended release; 'Matched as a variant ...' a
    variant of the name; 'Matched Through Global Names: ...' the current name
    or a variant spelling from another source, found in COL; 'Vernacular Name
    Match: ...' the taxon a common name stands for (often a genus or family);
    'Fuzzy Match on Scientific Name ...' a similar name, a candidate to check;
    'Not in COL; name in: ...' no COL identifier, but the name exists in the
    sources listed; Not Found. Review all but exact matches. See the README
    for details.

The input file needs a header row naming the columns `dbpk`, `scientificName`, and `authorship`
(and optionally `kingdom` and `family`).  For example, to check names against the latest release of the
Catalogue of Life:

    $ java -jar sci_name_qc-{version}-{commit}-executable.jar -f names.csv -o results.csv -s COL

`-s COL` uses the latest release of the Catalogue of Life (ChecklistBank dataset `3LR`, the base release,
e.g. COL26 Base), as do the BDQ tests by default.  `-s COL_EXTENDED` uses the latest extended release instead
(ChecklistBank dataset `3LXR`, e.g. COL26.11 XR), which is what the Catalogue of Life web site searches: it adds
names from other sources to the base release, including many historical synonyms, at some cost in the quality
of the data (e.g. authorships such as "Linnaeus, C, 1766").  For messy historical data, COL_EXTENDED may be the
better choice: Harelda glacialis, for example, is not in the base release, but is in the extended release as a
synonym of Clangula hyemalis (Linnaeus, 1758).

    $ java -jar sci_name_qc-{version}-{commit}-executable.jar -f names.csv -o results.csv -s COL_EXTENDED -d

`-s COL_RETRY` goes further for names not found in the latest release of the Catalogue of Life, trying again,
in order, until one step finds the name:

1. the latest release of the Catalogue of Life, as `-s COL`;
2. the latest extended release, as `-s COL_EXTENDED`;
3. the ChecklistBank name matching service on the extended release, which matches variants of a name, such as
   another gender ending (Plectrophanes ornatus to Plectrophanes ornata);
4. the [Global Names verifier](https://verifier.globalnames.org/), across sources such as WoRMS, ITIS, the GBIF
   Backbone Taxonomy, IRMNG, BirdLife International, Sherborn's Index Animalium, ION and the IOC, Clements and
   Howard & Moore bird lists: where a source has the name as a synonym, its current name is looked up in the
   Catalogue of Life (Chamaepelia passerina to Columbina passerina), as is a variant spelling of the name;
5. for a name of at most four words, the vernacular names in the extended release: a name that is a vernacular
   name of a taxon (Coot: the genus Fulica; Wilson's Snipe: Gallinago delicata), or that ends most of the
   vernacular names in a taxon (Hummingbird: the subfamily Trochilinae).  Usages outside the taxon that holds
   most of them are ignored (Motmot is also a vernacular name of a tree);
6. the most similar names in the Catalogue of Life, as a fuzzy match, as `-s COL`.

Otherwise, if Global Names finds the name in other sources, the result has no Catalogue of Life identifier, and
its match begins "Not in COL" and lists those sources (e.g. "Not in COL; name in: EOL, ION, Sherborn Index
Animalium"): the name exists, but its current status is not known to the Catalogue of Life.  The match column
says which step found each name ("in the extended release of COL", "Matched as a variant ...", "Matched Through
Global Names: ...", "Vernacular Name Match: ..."), so that the less certain matches can be reviewed.  With `-d`,
strings that the cleanup takes for vernacular names (Wilson's Snipe) are looked up as vernacular names, and a
genus that is a synonym is replaced by each of its accepted genera in both releases (a homonym such as
Calornis is a synonym of a butterfly genus in the base release, and of the bird genus Aplonis in the extended
release).  Each step costs requests to ChecklistBank, which asks for at most one request a second, so names not
found in the base release take several seconds each (repeated names are cached); COL_RETRY is meant for
batch lookups of messy historical data, not for the BDQ tests, which use the latest release.

    $ java -jar sci_name_qc-{version}-{commit}-executable.jar -f names.csv -o results.csv -s COL_RETRY -d

##### Choosing a Catalogue of Life option

| Option | Use for | Speed |
|---|---|---|
| `-s COL` | current, clean names; the same release as the BDQ tests | about a second a name |
| `-s COL_EXTENDED` | historical names, where the extended release's extra synonyms help | about a second a name |
| `-s COL_RETRY` | messy historical data: transcribed labels, ledgers, old literature | several seconds for each name not in the base release |

Add `-d` for dirty data.  Run one lookup against ChecklistBank at a time: it limits requests, and parallel
runs slow each other down with retries.

##### Reading the match column with COL_RETRY

| match begins with | meaning | what to do |
|---|---|---|
| Exact Match, Author ..., Multiple Matches | found as given in the base release | as with `-s COL` |
| ...; in the extended release of COL | found as given, only in the extended release | usually accept; check odd synonymies |
| Matched as a variant | a variant of the name (e.g. another gender ending) in the extended release | usually accept |
| Matched Through Global Names | another source has the name as a synonym of, or a variant spelling of, a name found in COL | review |
| Vernacular Name Match | the taxon a common name stands for, often a genus or family | review; the result is a higher taxon |
| Fuzzy Match on Scientific Name | similar names in COL, possible misspellings | review: candidates, not matches |
| Not in COL | no COL identifier; the name exists in the sources listed (e.g. Sherborn Index Animalium) | look the name up in those sources |
| Not Found, Not Found as a Vernacular Name | nothing found | check the transcription |

With `-d`, the cleaningNotes column also records how a name was found (e.g. "genus [Calornis] a synonym of
[Aplonis]; matched as [Aplonis metallica]").

With `-s IPNI`, names are looked up in the International Plant Names Index through the IPNI API
(https://www.ipni.org/api/1/): an exact match on the name (an infraspecific name matches without its rank
marker), suppressed records left out and duplicate records of the same name and authorship counted once.  A
name not in IPNI is looked up as a possible misspelling among the IPNI names held by the
[Global Names verifier](https://verifier.globalnames.org/), and reported as a fuzzy match; if the IPNI API cannot
be reached, those names are used instead.  IPNI is a nomenclator: results have no taxonomic status or accepted
name.  (`GBIF_IPNI` looks names up in GBIF's copy of IPNI instead.)

### GbifToCol: Catalogue of Life identifiers for GBIF Backbone Taxonomy identifiers

Finds the Catalogue of Life identifier, `col:{id}` (registered at identifiers.org and Bioregistry, e.g.
https://identifiers.org/col:4QHKG), for each GBIF Backbone Taxonomy identifier (`gbif:{key}`, or a link such
as `https://www.gbif.org/species/{key}`) in a file, one per line or in the first column of a CSV file.  The name
is looked up in GBIF, then the same name at the same rank and in the same kingdom in the Catalogue of Life, and
the authorships are compared (with IPNI standard forms for botanical authors).  The identifier is that of the
name given: a GBIF synonym maps to the COL name usage of the synonym, not to COL's accepted name.  An
identifier is proposed only for a single match (EXACT, SAME_AUTHORSHIP, or NAME_ONLY where one source has no
authorship); otherwise the match is AMBIGUOUS, AUTHORSHIP_DIFFERS, or NOT_FOUND, with the candidates in the remark.

    $ java -cp sci_name_qc-{version}-{commit}-executable.jar org.filteredpush.qc.sciname.GbifToCol -h
    usage: GbifToCol
     -f,--file <arg>      Input file: GBIF identifiers (gbif:{key},
                          https://www.gbif.org/species/{key}), one per line, or
                          in the first column of a CSV file.
     -h,--help            Print this message.
     -o,--output <arg>    Output CSV file, default gbif_to_col.csv.
     -r,--release <arg>   Catalogue of Life release: Latest (default), or a
                          ChecklistBank dataset key or release alias, e.g.
                          317005, COL25.

#### Processing output to sql

Example regex (in vim) to convert csv output to sql queries to add WoRMS guids to MCZbase:

	%s/"\([0-9]\+\)","[A-Za-z.() ]\+",".*","\(urn:lsid:marinespecies.org:taxname:[0-9]\+\)",".*$/update taxonomy set taxonid = '\2', taxonid_guid_type = 'WoRMS LSID' where taxonid is null and taxon_name_id = \1;/


## DwCSciNameQC - for Fit4U Framework

Class: org.filteredpush.qc.sciname.DwCSciNameDQ

Implements the TDWG BDQ TG2 Scientific Name (NAME) tests.

## Remote service client configuration (WoRMS, IRMNG, Catalogue of Life, IPNI)

WoRMSService, IRMNGService, COLService (the Catalogue of Life, through ChecklistBank), and IPNIAuthorService (IPNI standard forms
of botanical author names) share a single configured HTTP client per service, which:

- identifies itself with the User-Agent `FilteredPush-sci_name_qc/{version} (+https://github.com/FilteredPush/sci_name_qc)`,
- reuses connections (connection pooling and keep-alive) and has explicit connect, read, and write timeouts,
- limits the number of concurrent in-flight requests to each service, and the minimum interval between requests, 
  so that many concurrent callers (e.g. multithreaded test execution) produce a throttled stream of requests rather than a burst,
- retries only plausibly transient failures (HTTP 408, 429, 500, 502, 503, 504, and connection failures), with exponential 
  backoff and jitter, honoring a `Retry-After` header, and does not retry other failures (e.g. 400, 401, 403, 404),
- retries each call to the service separately (so, for example, a failed habitat lookup does not resend the search by name), 
  for `validate()` and for the static lookup methods (`lookupTaxon`, `lookupTaxonByID`, `lookupGenus`, `lookupTaxonAtRank`, 
  `simpleNameSearch`, `nameComparisonSearch`), which report failures as an `ApiException` carrying the HTTP status code,
- caches the results of `validate()` (keyed on scientific name, authorship, and kingdom), of searches by name, and of record 
  lookups by AphiaID/IRMNG_ID (used for habitat lookups and `lookupTaxonByID`), shared by `validate()` and the static lookup 
  methods, so repeated lookups are not resent to the service,
- makes a single request when several threads look up the same value at once, sharing the result between them,
- remembers a failed lookup for a period, during which the same lookup fails without being resent,
- waits a limited time for a turn to make a request, rather than blocking indefinitely behind a slow service,
- has a circuit breaker for each service: after a number of consecutive failed calls, calls fail without being sent 
  (with a `ServiceUnavailableException`, a `ServiceException`) for a period, then a single trial call is allowed, 
  and calls resume if it succeeds.  Responses with non-transient error statuses (e.g. 404) show the service is responding, 
  so do not count as failures.

The items above about `validate()`, the static lookup methods, and record lookups by AphiaID/IRMNG_ID apply to WoRMS and IRMNG.  
COLService caches the response to each request (keyed on the request URL), and IPNIAuthorService caches each author's standard form; 
otherwise the same throttling, retries, circuit breaker, and remembered failures apply.

Failures are logged, and reported in `ServiceException` messages, with the HTTP status code, request URL, `Retry-After` and 
`Content-Type` headers, and (truncated) response body, or with the type of connection failure.  `ServiceException.getHttpStatusCode()` 
returns the HTTP status code (or 0 for connection and parsing failures).

These settings can be changed with java system properties, or with the static setters on `org.filteredpush.qc.sciname.services.ServiceClientConfig`:

| System property | Default | Meaning |
| --- | --- | --- |
| `sci_name_qc.userAgent` | `FilteredPush-sci_name_qc/{version} (+https://github.com/FilteredPush/sci_name_qc)` | User-Agent header |
| `sci_name_qc.maxRetries` | 3 | Retries after a transient failure (total attempts = maxRetries + 1) |
| `sci_name_qc.backoffBaseMillis` | 500 | Base delay for exponential backoff |
| `sci_name_qc.backoffMaxMillis` | 8000 | Maximum backoff delay |
| `sci_name_qc.maxRetryAfterMillis` | 30000 | Longest `Retry-After` that will be waited for, longer requests fail without retrying |
| `sci_name_qc.maxConcurrentRequests` | 2 | Maximum concurrent in-flight requests to each service |
| `sci_name_qc.minRequestIntervalMillis` | 250 | Minimum interval between the start of requests to each service (0 for none). Catalogue of Life always uses one request at a time, at least 1000 ms apart |
| `sci_name_qc.connectTimeoutMillis` | 10000 | Connect timeout |
| `sci_name_qc.readTimeoutMillis` | 30000 | Read timeout |
| `sci_name_qc.writeTimeoutMillis` | 30000 | Write timeout |
| `sci_name_qc.cacheSize` | 10000 | Maximum entries in each lookup cache, 0 disables caching |
| `sci_name_qc.acquireTimeoutMillis` | 60000 | Longest wait for a turn to make a request, after which it fails without being sent |
| `sci_name_qc.failureCacheMillis` | 60000 | How long a failed lookup is remembered, 0 to not remember failures |
| `sci_name_qc.circuitBreakerThreshold` | 5 | Consecutive failed calls that trip the circuit breaker for a service, 0 to disable it |
| `sci_name_qc.circuitBreakerOpenMillis` | 60000 | How long calls fail without being sent once the circuit breaker has tripped |

The retry, backoff, cache size, failure cache, and circuit breaker settings take effect immediately (see below for how a change 
to the failure cache applies to failures already remembered), the User-Agent, timeout, 
concurrency, acquire timeout, and request interval settings are read when the client for a service is first used, so should be set before any lookups are made, for example:

    java -Dsci_name_qc.maxConcurrentRequests=4 -Dsci_name_qc.maxRetries=5 -jar ...

### Remembered failures (`sci_name_qc.failureCacheMillis`)

When a lookup fails, after any retries, the failure is remembered for `sci_name_qc.failureCacheMillis` (default 60000 ms, one minute). 
Until then, repeating the same lookup fails immediately without sending a request to the service.  This keeps a failing lookup 
from being resent for every record that contains the same name.

- **What is remembered:** failures after retries have been exhausted, including non-transient HTTP errors (e.g. 400, 403, 404) 
  and responses that could not be parsed.  Failures are not remembered for calls that were never sent (the circuit breaker was 
  open, or no turn to make the request became available in time), or that were interrupted.
- **What counts as the same lookup:** failures are remembered for each cached lookup separately: 
  - `validate()`: the scientific name, authorship, and kingdom;
  - searches by name: the name and the marine only flag;
  - record lookups: the AphiaID or IRMNG_ID.
  
  Because `validate()` and the static lookup methods share the searches by name, a failed search for a name also affects the 
  other lookups of that name (e.g. `validate()` with a different authorship, or `lookupTaxon()`), until the failure expires.
- **How a remembered failure is reported:** as a `ServiceUnavailableException` (a `ServiceException`), with a message starting 
  `Lookup failed recently, not resending for another N ms:` followed by the original failure, and with the original HTTP status 
  code from `getHttpStatusCode()`.  The static lookup methods report it as an `ApiException` with that status code.  The BDQ tests 
  report it, as they report other service failures, as EXTERNAL_PREREQUISITES_NOT_MET, with the message in the result comments.  
  A WoRMS 403 (a name WoRMS will not look up) is still treated as no match when it is remembered.
- **The drawback:** if the service recovers during the period, lookups that failed shortly before still fail until their failures 
  expire.

Setting `sci_name_qc.failureCacheMillis=0` turns this off, so every lookup that is not answered from the cache is sent to the 
service again, with its retries:

    java -Dsci_name_qc.failureCacheMillis=0 -jar ...

or, in code, `ServiceClientConfig.setFailureCacheMillis(0L);`.  The change applies to failures that happen after it is made.  
Failures already remembered continue to apply until they expire, or until they are cleared with `WoRMSService.clearCaches()`, 
`IRMNGService.clearCaches()`, or `COLService.clearCaches()`, which clear both the cached results and the remembered failures for that service.

Related settings work independently of `sci_name_qc.failureCacheMillis`:

- `sci_name_qc.cacheSize=0` stops results (including "no match" results) being cached, but failures are still remembered (unless 
  `sci_name_qc.failureCacheMillis=0` is also set), and threads looking up the same value at the same moment still share a single request.
- The circuit breaker still stops calls to a service that keeps failing, whatever `sci_name_qc.failureCacheMillis` is set to.  
  `sci_name_qc.circuitBreakerThreshold=0` disables it.  An open circuit breaker can be closed with 
  `CircuitBreaker.forService(WoRMSService.SERVICE_NAME).reset()` (or `IRMNGService.SERVICE_NAME`), or `CircuitBreaker.resetAll()`.
- With both `sci_name_qc.failureCacheMillis=0` and `sci_name_qc.circuitBreakerThreshold=0`, each lookup against a service that is 
  down makes all of its attempts (by default four, with backoff between them) before failing.


# Include using maven

Available in Maven Central.  

    <dependency>
        <groupId>org.filteredpush</groupId>
        <artifactId>sci_name_qc</artifactId>
        <version>1.3.1</version>
    </dependency>


# Building

To build an executable jar in the project directory (sci_name_qc-{version}-{commit}-executable.jar), run:

    mvn package

To install in your local maven repository run:

	mvn install

If javadoc errors in generated code are blocking a build and you want to be able to produce an artifact before addressing those, you can 
temporarily (these will still need to be addressed before deployment) suppress them to be just warnings with:

   mvn clean package -DadditionalJOption=-Xdoclint:none

# Testing on and offline

Tests are separated into those that can be run offline and those that require a connection to remote services (GBIF API, WoRMS Aphia API, IRMNG, the Global Names parser and verifier, IPNI, and the Catalogue of Life through the ChecklistBank API).

Tests requiring online access to remote services are run in the integration-test phase, which lies between the package and install phases.  So, invocation of

    mvn package

will run the tests that do not need online access to services, (as will mvn test), while invocation of

	mvn install

will run both these test and the integration tests that require access to online services (similarly mvn deploy).  
It is currently safe to invoke mvn integration-test from the command line, but this is not a recommended practice, 
as integration-tests are typically expected to start/stop a local jetty server in pre- and post- phases.  If you
have to run mvn install in an offline environment, you can use mvn install -DskipTests to prevent test failures
from the absence of a connection to these services from causing the build to fail.

# Developer deployment

Releases and snapshots are published to Maven Central through the [Sonatype Central Portal](https://central.sonatype.com/),
with the `central-publishing-maven-plugin`.  Deploying needs a Central Portal user token for the `org.filteredpush` namespace,
in a `<server>` with the id `central` in `~/.m2/settings.xml`, and, for releases, a GPG key to sign the artifacts.

To deploy a snapshot (the version in pom.xml ends in -SNAPSHOT) to https://central.sonatype.com/repository/maven-snapshots/:

    mvn clean deploy

To make a release:

1. Set the release version (remove -SNAPSHOT) in pom.xml, in the Maven dependency example in this README, and in the
   @Mechanism label (`…:v{version}`) in:

        src/main/java/org/filteredpush/qc/sciname/DwCSciNameDQ.java
        src/main/java/org/filteredpush/qc/sciname/DwCSciNameDQDefaults.java
        generation/sci_name_qc_DwCSciNameQC_kurator_ffdq.config
        generation/sci_name_qc_DwCSciNameQC_stubs_kurator_ffdq.config

   and commit ("Release version {version}").

2. Tag the release commit `v{version}`, and push the commit and the tag.

3. Deploy with the release profile, which adds signing and uploads the release to the Central Portal:

        mvn clean deploy -P release

   The upload is validated but not published automatically.  Log in to the Central Portal, check the deployment under
   [Deployments](https://central.sonatype.com/publishing/deployments), and publish it.  The release appears on
   [Maven Central](https://central.sonatype.com/artifact/org.filteredpush/sci_name_qc) after a short delay.

4. Create a GitHub release from the tag, with release notes.  Zenodo archives the release under the DOI above.
   Publishing the release runs the Release workflow (`.github/workflows/release.yaml`), which checks that the pom version
   matches the tag, builds the tagged commit, and attaches the executable jar, with SHA-256 and SHA-512 checksums, to the release.

5. Set the next development version (e.g. 1.2.2-SNAPSHOT after 1.2.1) in pom.xml and in the @Mechanism labels
   in the same files (not in the README's dependency example), and commit ("Updating version to … for ongoing work,
   in pom, source files, and generation configuration.").

## Related BDQ libraries and applications

This library is one of a set of libraries and applications for the draft TDWG [BDQ Standard](https://bdq.tdwg.org/) (Biodiversity Data Quality), about to go into public review ([review draft](https://bdq.tdwg.org/draft/)). None of them are part of the standard.

| Repository | Kind | Role | Available from |
|---|---|---|---|
| [ffdq-api](https://github.com/kurator-org/ffdq-api) | Library | Java annotations and result API for Test implementations | [Maven Central](https://central.sonatype.com/artifact/org.datakurator/ffdq-api), [latest release](https://github.com/kurator-org/ffdq-api/releases/latest) |
| [kurator-ffdq](https://github.com/kurator-org/kurator-ffdq) | Library | bdqffdq model, RDF reports, Test RDF generation and Test runner | [Maven Central](https://central.sonatype.com/artifact/org.datakurator/kurator-ffdq), [latest release](https://github.com/kurator-org/kurator-ffdq/releases/latest) |
| [sci_name_qc](https://github.com/FilteredPush/sci_name_qc) (this repository) | Test implementations | NAME Tests | [Maven Central](https://central.sonatype.com/artifact/org.filteredpush/sci_name_qc), [latest release](https://github.com/FilteredPush/sci_name_qc/releases/latest) |
| [event_date_qc](https://github.com/FilteredPush/event_date_qc) | Test implementations | TIME Tests | [Maven Central](https://central.sonatype.com/artifact/org.filteredpush/event_date_qc), [latest release](https://github.com/FilteredPush/event_date_qc/releases/latest) |
| [rec_occur_qc](https://github.com/FilteredPush/rec_occur_qc) | Test implementations | OTHER (metadata) Tests and SingleRecord Measures | [Maven Central](https://central.sonatype.com/artifact/org.filteredpush/rec_occur_qc), [latest release](https://github.com/FilteredPush/rec_occur_qc/releases/latest) |
| [geo_ref_qc](https://github.com/FilteredPush/geo_ref_qc) | Test implementations | SPACE Tests | [Maven Central](https://central.sonatype.com/artifact/org.filteredpush/geo_ref_qc), [latest release](https://github.com/FilteredPush/geo_ref_qc/releases/latest) |
| [bdqtestrunner](https://github.com/FilteredPush/bdqtestrunner) | Application | Checks Test implementations against the BDQ Test validation data | [latest release](https://github.com/FilteredPush/bdqtestrunner/releases/latest) |
| [bdq_workbench](https://github.com/FilteredPush/bdq_workbench) | Application | Runs BDQ Tests over Darwin Core data for a Use Case | [latest release](https://github.com/FilteredPush/bdq_workbench/releases/latest) |
| [bdq_usecase_builder](https://github.com/FilteredPush/bdq_usecase_builder) | Application | Authors Use Cases and Test definitions | [latest release](https://github.com/FilteredPush/bdq_usecase_builder/releases/latest) |
| [bdq_issue_to_csv](https://github.com/kurator-org/bdq_issue_to_csv) | Application | Converts tdwg/bdq Test issues to a term-version CSV | [latest release](https://github.com/kurator-org/bdq_issue_to_csv/releases/latest) |
