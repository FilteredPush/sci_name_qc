/** 
 * COLRetryServiceIT.java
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

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

import edu.harvard.mcz.nametools.NameUsage;

/**
 * Tests of COLRetryService that query ChecklistBank and the Global Names verifier.
 *
 * @author mole
 */
public class COLRetryServiceIT {

	private NameUsage validate(String name) throws ServiceException {
		NameUsage toValidate = new NameUsage();
		toValidate.setScientificName(name);
		toValidate.setAuthorship("");
		return new COLRetryService().validate(toValidate);
	}

	@Test
	public void testFoundInBaseRelease() throws Exception {
		NameUsage result = validate("Clangula hyemalis");
		assertNotNull(result);
		assertEquals("Exact Match", result.getMatchDescription());
	}

	@Test
	public void testExtendedRelease() throws Exception {
		// a synonym only in the extended release
		NameUsage result = validate("Harelda glacialis");
		assertNotNull(result);
		assertEquals("col:VD4W6", result.getGuid());
		assertEquals("Clangula hyemalis", result.getAcceptedName());
		assertTrue(result.getMatchDescription(), result.getMatchDescription().endsWith("in the extended release of COL"));
	}

	@Test
	public void testVariant() throws Exception {
		// another gender ending: Plectrophanes ornata in COL
		NameUsage result = validate("Plectrophanes ornatus");
		assertNotNull(result);
		assertEquals("Calcarius ornatus", result.getAcceptedName());
		assertTrue(result.getMatchDescription(), result.getMatchDescription().startsWith("Matched as a variant"));
		assertEquals("Plectrophanes ornatus", result.getOriginalScientificName());
	}

	@Test
	public void testGlobalNames() throws Exception {
		// a synonym in other sources, its current name in COL
		NameUsage result = validate("Chamaepelia passerina");
		assertNotNull(result);
		assertEquals("Columbina passerina", result.getCanonicalName());
		assertTrue(result.getMatchDescription(), result.getMatchDescription().startsWith(COLRetryService.GLOBAL_NAMES_MATCH));
		assertEquals("Chamaepelia passerina", result.getOriginalScientificName());
	}

	@Test
	public void testVernacular() throws Exception {
		NameUsage result = validate("Coot");
		assertNotNull(result);
		assertEquals("Fulica", result.getCanonicalName());
		assertTrue(result.getMatchDescription(), result.getMatchDescription().startsWith(COLRetryService.VERNACULAR_MATCH));

		// also a vernacular name of a tree (Ceiba acuminata), ignored
		result = validate("Motmot");
		assertNotNull(result);
		assertEquals("Momotidae", result.getCanonicalName());

		// no exact vernacular name: the taxon of most of the names ending in Hummingbird
		NameUsage toValidate = new NameUsage();
		toValidate.setScientificName("Hummingbird");
		result = new COLRetryService().lookupVernacular(toValidate);
		assertNotNull(result);
		assertEquals("Trochilidae", result.getFamily()==null ? result.getCanonicalName() : result.getFamily());
	}

	@Test
	public void testNotInCOL() throws Exception {
		// in Sherborn's Index Animalium, EOL, ..., not in COL
		NameUsage result = validate("Sittella leucocephala");
		assertNotNull(result);
		assertTrue(result.getMatchDescription(), result.getMatchDescription().startsWith(COLRetryService.NOT_IN_COL));
		assertEquals("", result.getGuid());
	}

	@Test
	public void testAcceptedGenera() throws Exception {
		// a homonym: a synonym of a butterfly genus in the base release, also of a bird genus in the extended release
		List<String> genera = new COLRetryService().acceptedGenera("Calornis");
		assertTrue(genera.toString(), genera.contains("Acraea"));
		assertTrue(genera.toString(), genera.contains("Aplonis"));
	}
}
