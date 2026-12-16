/** 
 * BatchRunner.java
 * 
 * Copyright 2022 President and Fellows of Harvard College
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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.QuoteMode;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.filteredpush.qc.sciname.services.COLRetryService;
import org.filteredpush.qc.sciname.services.ServiceException;
import org.filteredpush.qc.sciname.services.Validator;

import edu.harvard.mcz.nametools.NameComparison;
import edu.harvard.mcz.nametools.NameUsage;

/**
 * <p>BatchRunner class.</p>
 *
 * @author mole
 * @version $Id: $Id
 */
public class BatchRunner {

	private static final Log logger = LogFactory.getLog(BatchRunner.class);

	private File inputFile;
	private File outputFile;
	private Validator validator;
	private boolean dirty = false;
	
	/**
	 * Constructor for a BatchRunner to read scientific names from an input file, run them against
	 * specfied validator class, and write the output to an output file.
	 *
	 * @param inputFileName containing a list of taxon names to evaluate
	 * @param outputFileName into which to write results.
	 * @param validator to apply to the names
	 * @throws org.filteredpush.qc.sciname.FileException if there is a problem reading the input file
	 *  or writing the output file.
	 */
	public BatchRunner(String inputFileName, String outputFileName, Validator validator) throws FileException {
		this(inputFileName, outputFileName, validator, false);
	}

	/**
	 * Constructor for a BatchRunner to read scientific names from an input file, run them against
	 * specfied validator class, and write the output to an output file, optionally cleaning up
	 * dirty names first (see {@link DirtyNameCleaner}).
	 *
	 * @param inputFileName containing a list of taxon names to evaluate
	 * @param outputFileName into which to write results.
	 * @param validator to apply to the names
	 * @param dirty if true, clean up each name and authorship before lookup, and add the columns
	 *   inputScientificName, inputAuthorship, cleanedScientificName, cleanedAuthorship and cleaningNotes
	 *   to the output
	 * @throws org.filteredpush.qc.sciname.FileException if there is a problem reading the input file
	 *  or writing the output file.
	 */
	public BatchRunner(String inputFileName, String outputFileName, Validator validator, boolean dirty) throws FileException {
	   File targetInputFile = new File(inputFileName);
	   if (targetInputFile.exists() && targetInputFile.canRead()) { 
		   this.inputFile = targetInputFile;
	   } else { 
		   throw new FileException("Unable to read input file [" + inputFileName + "].");
	   }
	   if (outputFileName==null || outputFileName.trim().length()==0) { 
		   outputFileName = inputFile.getName().substring(0, inputFile.getName().indexOf(".")).concat("_out_").concat(LocalDate.now().toString().replace("-","_")).concat(".csv");
	   }
	   File targetOutputFile = new File(outputFileName);
	   if (targetOutputFile.exists()) { 
		   throw new FileException("Output file [" + outputFileName + "] exists, won't overwrite.");
	   }
	   this.outputFile = targetOutputFile;
	   this.validator = validator;
	   this.dirty = dirty;
	}

	/**
	 * Execute the batch operation.
	 *
	 * @return success of the batch operation
	 */
	public boolean runBatch() { 
		boolean result = false;
		
		logger.debug("Reading from " + inputFile.getName());
		try {
			
			BufferedReader reader = new BufferedReader(new FileReader(inputFile));
			CSVParser records = CSVFormat.DEFAULT.withFirstRecordAsHeader().parse(reader);

			List<String> headerNames = new ArrayList<String>();
			headerNames.add("dbpk");
			headerNames.add("scientificName");
			headerNames.add("authorship");
			headerNames.add("guid");
			headerNames.add("match");
			headerNames.add("nameMatch");
			headerNames.add("sciNameWas");
			headerNames.add("authorWas");
			headerNames.add("authorSimilarity");
			headerNames.add("nameSimilarity");
			if (validator.supportedExtensionTerms().size() > 0) {
				headerNames.addAll(validator.supportedExtensionTerms());
			}
			headerNames.add("acceptedAsName");
			headerNames.add("acceptedAsNameAuthorship");
			if (dirty) { 
				headerNames.add("inputScientificName");
				headerNames.add("inputAuthorship");
				headerNames.add("cleanedScientificName");
				headerNames.add("cleanedAuthorship");
				headerNames.add("cleaningNotes");
			}

			BufferedWriter writer = new BufferedWriter(new FileWriter(outputFile));
			CSVPrinter printer = new CSVPrinter(writer, 
					CSVFormat.DEFAULT.withQuoteMode(QuoteMode.ALL).withHeader(headerNames.toArray(new String[headerNames.size()])));

			Iterator<CSVRecord> recordIterator = records.iterator();
			while (recordIterator.hasNext()) {
				CSVRecord line = recordIterator.next();
				logger.debug(line.get("dbpk"));
				NameUsage usage = new NameUsage();
				usage.setInputDbPK(Integer.parseInt(line.get("dbpk")));
				usage.setScientificName(line.get("scientificName"));
				usage.setAuthorship(line.get("authorship"));
				if (line.toMap().containsKey("kingdom")) { 
					usage.setKingdom(line.get("kingdom"));
				} 
				if (line.toMap().containsKey("family")) { 
					usage.setFamily(line.get("family"));
				} 

				DirtyNameCleaner.CleanedName cleaned = null;
				if (dirty) { 
					cleaned = DirtyNameCleaner.clean(usage.getScientificName(), usage.getAuthorship());
					usage.setScientificName(cleaned.getScientificName());
					usage.setAuthorship(cleaned.getAuthorship());
				}

				List<String> columns = new ArrayList<String>();
				try { 
					NameUsage vUsage = null;
					if (cleaned!=null && !cleaned.isLookup() && cleaned.isProbableVernacular() 
							&& validator instanceof COLRetryService) { 
						// a probable vernacular name: look it up as one
						vUsage = ((COLRetryService)validator).lookupVernacular(usage);
						cleaned.lookedUpAsVernacular();
						if (vUsage==null) { 
							usage.setMatchDescription("Not Found as a Vernacular Name");
						}
					} else if (cleaned!=null && !cleaned.isLookup()) { 
						usage.setMatchDescription("Not Looked Up");
					} else { 
						vUsage = validator.validate(usage);
						if (cleaned!=null && !isGoodMatch(vUsage)) {
							NameUsage better = lookupDirty(usage, cleaned);
							if (better!=null) {
								vUsage = better;
							}
						}
						if (vUsage==null) { 
							usage.setMatchDescription("Not Found");
							logger.debug("Not found");
						}
					}
					if (vUsage!=null) {
						logger.debug(vUsage.getGuid());
						columns.add(Integer.valueOf(vUsage.getInputDbPK()).toString());
						columns.add(vUsage.getScientificName());
						columns.add(vUsage.getAuthorship());
						columns.add(vUsage.getGuid());
						columns.add(vUsage.getMatchDescription());
						columns.add(vUsage.getNameMatchDescription());
						columns.add(vUsage.getOriginalScientificName());
						columns.add(vUsage.getOriginalAuthorship());
						columns.add(Double.valueOf(vUsage.getAuthorshipStringEditDistance()).toString());
						columns.add(Double.valueOf(vUsage.getScientificNameStringEditDistance()).toString());
						if (validator.supportedExtensionTerms().size() > 0) {
							Map<String,String> terms = vUsage.getExtension();
							Iterator<String> addedTermIterator = validator.supportedExtensionTerms().iterator();
							while (addedTermIterator.hasNext()) { 
								// add in the order of the supportedExtenstionTerms list, to match the header.
								columns.add(terms.get(addedTermIterator.next()));
							}
						}
						columns.add(vUsage.getAcceptedName());
						columns.add(vUsage.getAcceptedAuthorship());
					} else { 
						columns.add(Integer.valueOf(usage.getInputDbPK()).toString());
						columns.add(usage.getScientificName());
						columns.add(usage.getAuthorship());
						columns.add(usage.getGuid());
						columns.add(usage.getMatchDescription());
						columns.add("");
						columns.add(usage.getOriginalScientificName());
						columns.add(usage.getOriginalAuthorship());
						columns.add(Double.valueOf(usage.getAuthorshipStringEditDistance()).toString());
						columns.add(Double.valueOf(usage.getScientificNameStringEditDistance()).toString());
						addEmptyExtensionColumns(columns);
					}
				} catch (ServiceException ex) { 
					logger.error(ex.getMessage());
					columns.clear();
					columns.add(Integer.valueOf(usage.getInputDbPK()).toString());
					columns.add("");
					columns.add("");
					columns.add("");
					columns.add("Error, Lookup Failed.");
					columns.add("");
					columns.add(usage.getOriginalScientificName());
					columns.add(usage.getOriginalAuthorship());
					columns.add("");
					columns.add("");
					addEmptyExtensionColumns(columns);
				}
				if (cleaned!=null) { 
					columns.add(cleaned.getInputScientificName());
					columns.add(cleaned.getInputAuthorship());
					columns.add(cleaned.getScientificName());
					columns.add(cleaned.getAuthorship());
					columns.add(cleaned.getNotesAsString());
				}
				printer.printRecord(columns);
				printer.flush();
			}
			records.close();
			reader.close();
			printer.close();
			writer.close();
			result = true;
		} catch (Exception e) { 
			logger.error(e.getMessage(), e);
		}
		return result;
	}

	/** Pad a row with empty extension term and accepted name columns. */
	private void addEmptyExtensionColumns(List<String> columns) { 
		for (int i = 0; i < validator.supportedExtensionTerms().size() + 2; i++) { 
			columns.add("");
		}
	}

	/** A match that is not a fuzzy match on the scientific name. */
	private static boolean isGoodMatch(NameUsage usage) { 
		return usage!=null && usage.getMatchDescription()!=null 
				&& !usage.getMatchDescription().startsWith(NameComparison.MATCH_FUZZY_SCINAME)
				&& !usage.getMatchDescription().startsWith(COLRetryService.NOT_IN_COL);
	}

	/**
	 * For a dirty name not found, or found only as a fuzzy match: look up the other readings of the
	 * input, then, for each reading, the name with its genus respelled or replaced by the accepted genus,
	 * then, for a trinomial, the species.  The first exact (not fuzzy) match is returned, and noted.
	 *
	 * @return the first exact match, or null
	 */
	private NameUsage lookupDirty(NameUsage usage, DirtyNameCleaner.CleanedName cleaned) throws ServiceException {
		// 1. the other readings, in order
		for (DirtyNameCleaner.Reading reading : cleaned.getAlternatives()) {
			NameUsage aUsage = validator.validate(copyForLookup(usage, reading.getScientificName(), reading.getAuthorship()));
			if (isGoodMatch(aUsage) && !(reading.isAuthorshipMustAgree() && aUsage.getMatchDescription().contains("Dissimilar"))) {
				cleaned.addNote("not found as cleaned; matched " + reading.getDescription() + ": " + reading);
				return aUsage;
			}
		}
		List<DirtyNameCleaner.Reading> readings = new ArrayList<DirtyNameCleaner.Reading>();
		readings.add(new DirtyNameCleaner.Reading(usage.getScientificName(), usage.getAuthorship(), "the cleaned name"));
		for (DirtyNameCleaner.Reading reading : cleaned.getAlternatives()) {
			if (!reading.isAuthorshipMustAgree()) {
				readings.add(reading);
			}
		}
		// 2. the genus respelled, or replaced by its accepted genus
		for (DirtyNameCleaner.Reading reading : readings) {
			NameUsage rUsage = otherGenus(usage, reading, cleaned);
			if (rUsage!=null) {
				return rUsage;
			}
		}
		// 3. the species of a trinomial (an infraspecific name not in the source)
		for (DirtyNameCleaner.Reading reading : readings) {
			String[] parts = reading.getScientificName().split(" ");
			if (parts.length >= 3) {
				DirtyNameCleaner.Reading species = new DirtyNameCleaner.Reading(parts[0] + " " + parts[1], "",
						"the species of " + reading.getDescription());
				NameUsage sUsage = validator.validate(copyForLookup(usage, species.getScientificName(), ""));
				if (isGoodMatch(sUsage)) {
					cleaned.addNote("not found; matched at species rank: " + species);
					return sUsage;
				}
				sUsage = otherGenus(usage, species, cleaned);
				if (sUsage!=null) {
					cleaned.addNote("matched at species rank");
					return sUsage;
				}
			}
		}
		return null;
	}

	/**
	 * Look up a binomial or trinomial with its genus respelled (the services' fuzzy searches do not catch
	 * a misspelled genus in a binomial), or replaced by the accepted name of the genus (Pyranga rubra to
	 * Piranga rubra).
	 *
	 * @return the match with the other genus, if it is an exact (not a fuzzy) match on the name, else null
	 */
	private NameUsage otherGenus(NameUsage usage, DirtyNameCleaner.Reading reading, DirtyNameCleaner.CleanedName cleaned) throws ServiceException {
		String name = reading.getScientificName();
		int space = name.indexOf(' ');
		if (space < 0) {
			return null;
		}
		String genus = name.substring(0, space);
		NameUsage gUsage = validator.validate(copyForLookup(usage, genus, ""));
		if (gUsage==null) {
			return null;
		}
		String otherGenus = null;
		String how = null;
		if (isUninomial(gUsage.getCanonicalName()) && !gUsage.getCanonicalName().equals(genus)) {
			// a fuzzy match: Shyrapicus to Sphyrapicus
			otherGenus = gUsage.getCanonicalName();
			how = "respelled";
		} else if (isUninomial(gUsage.getAcceptedName()) && !gUsage.getAcceptedName().equals(genus)) {
			// the genus is a synonym: Pyranga, accepted as Piranga
			otherGenus = gUsage.getAcceptedName();
			how = "a synonym of";
		}
		List<String> otherGenera = new ArrayList<String>();
		if (otherGenus!=null) {
			otherGenera.add(otherGenus);
		}
		if (validator instanceof COLRetryService && !"respelled".equals(how)) {
			// all the accepted genera of a homonym, in the base and extended releases
			for (String accepted : ((COLRetryService)validator).acceptedGenera(genus)) {
				if (!otherGenera.contains(accepted)) {
					otherGenera.add(accepted);
				}
			}
			how = "a synonym of";
		}
		for (String other : otherGenera) {
			String respelled = other + name.substring(space);
			NameUsage rUsage = validator.validate(copyForLookup(usage, respelled, reading.getAuthorship()));
			if (isGoodMatch(rUsage)) {
				cleaned.addNote("not found; genus [" + genus + "] " + how + " [" + other + "]; matched as [" + respelled + "]");
				return rUsage;
			}
		}
		return null;
	}

	private static boolean isUninomial(String name) {
		return name!=null && name.matches("[A-Z][a-z]+");
	}

	/** A copy of the input usage, with a different name and authorship, for a second lookup. */
	private static NameUsage copyForLookup(NameUsage usage, String scientificName, String authorship) { 
		NameUsage result = new NameUsage();
		result.setInputDbPK(usage.getInputDbPK());
		result.setScientificName(scientificName);
		result.setAuthorship(authorship);
		result.setKingdom(usage.getKingdom());
		result.setFamily(usage.getFamily());
		return result;
	}
	
}
