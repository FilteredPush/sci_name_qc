/**
 * RankAuthorityLoader_IT.java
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

import static org.junit.Assert.*;

import java.util.Map;

import org.filteredpush.qc.sciname.DwCSciNameDQ;
import org.junit.Test;
import org.datakurator.ffdq.api.DQResponse;
import org.datakurator.ffdq.api.result.AmendmentValue;
import org.datakurator.ffdq.api.result.ComplianceValue;
import org.datakurator.ffdq.model.ResultState;

/**
 * Integration tests (they read https://rs.gbif.org/vocabulary/gbif/rank.xml) for the
 * titles of every preferred and alternative group of the GBIF rank vocabulary.
 */
public class RankAuthorityLoader_IT {

	@Test
	public void testLoadsEveryTitleOfAGroup() throws Exception {
		RankAuthorityLoader loader = new RankAuthorityLoader();
		loader.load();
		Map<String,String> values = loader.getValues();
		// The third title of a preferred group and of an alternative group.
		assertEquals("domain", values.get("domínio"));
		assertEquals("domain", values.get("superkingdom"));
		assertEquals("species", values.get("especie"));
	}

	@Test
	public void testLaterTitleIsStandardAndAmended() {
		DQResponse<ComplianceValue> validation = DwCSciNameDQ.validationTaxonrankStandard("domínio", null);
		assertEquals(ResultState.RUN_HAS_RESULT.getLabel(), validation.getResultState().getLabel());
		assertEquals(ComplianceValue.COMPLIANT.getLabel(), validation.getValue().getLabel());

		DQResponse<AmendmentValue> amendment = DwCSciNameDQ.amendmentTaxonrankStandardized("domínio", null);
		assertEquals(ResultState.AMENDED.getLabel(), amendment.getResultState().getLabel());
		assertEquals("domain", amendment.getValue().getObject().get("dwc:taxonRank"));
	}

}
