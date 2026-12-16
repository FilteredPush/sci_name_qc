/** 
 * TestIPNIService.java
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

import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.Test;

import edu.harvard.mcz.nametools.NameUsage;

/**
 * Offline tests of IPNIService.
 *
 * @author mole
 */
public class TestIPNIService {

	@Test
	public void testSameName() {
		assertTrue(IPNIService.sameName("Quercus alba", "quercus  alba"));
		assertTrue(IPNIService.sameName("Quercus alba var. latiloba", "Quercus alba latiloba"));
		assertTrue(IPNIService.sameName("Quercus alba f. latiloba", "Quercus alba latiloba"));
		assertFalse(IPNIService.sameName("Quercus alba var. latiloba", "Quercus alba"));
		assertFalse(IPNIService.sameName("Quercus alba", null));
	}

	@Test
	public void testNameUsage() throws Exception {
		JSONObject record = (JSONObject) new JSONParser().parse(
				"{\"name\":\"Quercus alba\",\"authors\":\"L.\",\"rank\":\"spec.\",\"family\":\"Fagaceae\",\"id\":\"295763-1\",\"recordType\":\"citation\"}");
		NameUsage usage = IPNIService.nameUsage(record);
		assertEquals("Quercus alba", usage.getCanonicalName());
		assertEquals("L.", usage.getAuthorship());
		assertEquals("Fagaceae", usage.getFamily());
		assertEquals("Plantae", usage.getKingdom());
		assertEquals("urn:lsid:ipni.org:names:295763-1", usage.getGuid());
		assertEquals(IPNIService.SERVICE_NAME, usage.getSourceAuthority());
	}
}
