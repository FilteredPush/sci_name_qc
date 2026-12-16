/** 
 * IPNIServiceIT.java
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

import edu.harvard.mcz.nametools.NameComparison;
import edu.harvard.mcz.nametools.NameUsage;

/**
 * Tests of IPNIService that query IPNI and the Global Names verifier.
 *
 * @author mole
 */
public class IPNIServiceIT {

	private NameUsage validate(String name, String authorship) throws ServiceException {
		NameUsage toValidate = new NameUsage();
		toValidate.setScientificName(name);
		toValidate.setAuthorship(authorship);
		return new IPNIService().validate(toValidate);
	}

	@Test
	public void testLookupName() throws Exception {
		List<NameUsage> result = new IPNIService().lookupName("Quercus alba");
		assertEquals(1, result.size());
		assertEquals("Quercus alba", result.get(0).getCanonicalName());
		assertEquals("L.", result.get(0).getAuthorship());
		assertEquals("urn:lsid:ipni.org:names:295763-1", result.get(0).getGuid());

		// a genus, not the many names in it
		result = new IPNIService().lookupName("Quercus");
		assertEquals(1, result.size());
		assertEquals("urn:lsid:ipni.org:names:325819-2", result.get(0).getGuid());

		// rank marker absent from the name provided
		result = new IPNIService().lookupName("Quercus alba latiloba");
		assertEquals(2, result.size());

		// duplicate records of the same name and authorship count once
		result = new IPNIService().lookupName("Sisyrinchium bermudiana");
		assertEquals(1, result.size());

		// not a plant name
		assertTrue(new IPNIService().lookupName("Sclerobunus").isEmpty());
	}

	@Test
	public void testLookupById() throws Exception {
		NameUsage result = new IPNIService().lookupById("urn:lsid:ipni.org:names:295763-1");
		assertEquals("Quercus alba", result.getCanonicalName());
		assertNull(new IPNIService().lookupById("0-0"));
	}

	@Test
	public void testValidate() throws Exception {
		NameUsage result = validate("Quercus alba", "L.");
		assertEquals(NameComparison.MATCH_EXACT, result.getMatchDescription());
		assertEquals("urn:lsid:ipni.org:names:295763-1", result.getGuid());

		result = validate("Quercus alba", "");
		assertEquals(NameComparison.MATCH_EXACT, result.getMatchDescription());
		assertEquals("L.", result.getAuthorship());

		result = validate("Quercus alba", "Linnaeus");
		assertEquals("L.", result.getAuthorship());
		assertFalse(NameComparison.MATCH_EXACT.equals(result.getMatchDescription()));

		// a misspelling, found by the Global Names verifier
		result = validate("Quercus albba", "L.");
		assertTrue(result.getMatchDescription().startsWith(NameComparison.MATCH_FUZZY_SCINAME));
		assertEquals("Quercus alba", result.getCanonicalName());

		assertNull(validate("Sclerobunus", ""));
	}
}
