package org.filteredpush.qc.sciname;

import static org.junit.Assert.*;

import org.datakurator.ffdq.api.DQResponse;
import org.datakurator.ffdq.api.result.ComplianceValue;
import org.datakurator.ffdq.model.ResultState;
import org.junit.Test;

/**
 * Integration tests (live) of VALIDATION_SCIENTIFICNAME_FOUND against the Catalogue of Life, WoRMS and
 * IRMNG: exact, non-exact (authorship), misspelled and absent names, and the comment of each outcome.
 */
public class DwCSciNameDQ_Found_IT {

	private static DQResponse<ComplianceValue> found(String name, SciNameSourceAuthority authority) {
		DQResponse<ComplianceValue> result = DwCSciNameDQ.validationScientificnameFound(name, authority);
		assertEquals(ResultState.RUN_HAS_RESULT, result.getResultState());
		assertFalse(SciNameUtils.isEmpty(result.getComment()));
		return result;
	}

	private static void assertExact(String name, SciNameSourceAuthority authority) {
		DQResponse<ComplianceValue> result = found(name, authority);
		assertEquals(result.getComment(), ComplianceValue.COMPLIANT, result.getValue());
		assertTrue(result.getComment(), result.getComment().startsWith("Exact Match found for [" + name + "]"));
	}

	private static DQResponse<ComplianceValue> assertNotCompliant(String name, SciNameSourceAuthority authority, String... fragments) {
		DQResponse<ComplianceValue> result = found(name, authority);
		assertEquals(result.getComment(), ComplianceValue.NOT_COMPLIANT, result.getValue());
		for (String fragment : fragments) {
			assertTrue(result.getComment(), result.getComment().contains(fragment));
		}
		return result;
	}

	@Test
	public void testCatalogueOfLife() throws SourceAuthorityException {
		SciNameSourceAuthority col = new SciNameSourceAuthority("CatalogOfLife:Latest");
		assertExact("Murex brevispina Lamarck, 1822", col);
		assertExact("Carcharodon carcharias (Linnaeus, 1758)", col);
		assertExact("Quercus alba L.", col);
		// COL matches a name without its authorship.
		assertExact("Murex brevispina", col);
		// A misspelled author is a non-exact match that reports the edit distances.
		assertNotCompliant("Carcharodon carcharias (Linneaus, 1758)", col, "No Exact Match found",
				"Non-Exact match [Carcharodon carcharias (Linnaeus, 1758)]", "Authorship string edit distance");
		// A misspelled name reports the similar names found in COL.
		assertNotCompliant("Puma concolour", col, "Fuzzy Match on Scientific Name", "similar names in Catalogue of Life",
				"Puma concolor (Linnaeus, 1771)");
		assertNotCompliant("Murex notarealspecies", col, "No Match found");
		assertNotCompliant("Aus", col, "No Match found");
	}

	@Test
	public void testWoRMSAndIRMNG() throws SourceAuthorityException {
		for (EnumSciNameSourceAuthority which : new EnumSciNameSourceAuthority[] { EnumSciNameSourceAuthority.WORMS, EnumSciNameSourceAuthority.IRMNG }) {
			SciNameSourceAuthority authority = new SciNameSourceAuthority(which);
			assertExact("Murex brevispina Lamarck, 1822", authority);
			assertExact("Carcharodon carcharias (Linnaeus, 1758)", authority);
			assertExact("Echinus esculentus Linnaeus, 1758", authority);
			// Only the name and authorship together are an exact match: a name without its authorship is not.
			assertNotCompliant("Murex brevispina", authority, "Author Added", "Non-Exact match [Murex brevispina Lamarck, 1822]");
			assertNotCompliant("Murex brevispina Lamark, 1822", authority, "Similar Author, Year Exact");
			assertNotCompliant("Carcharodon carcharias (Linneaus, 1758)", authority, "Slightly Similar Author");
			assertNotCompliant("Murex brevispinna Lamarck, 1822", authority, "Non-Exact match [Murex brevispina Lamarck, 1822]",
					"Fuzzy Match on Scientific Name");
			assertNotCompliant("Puma concolour", authority, "Non-Exact match [Puma concolor (Linnaeus, 1771)]");
			assertNotCompliant("Murex notarealspecies", authority, "No Match found");
			assertNotCompliant("Aus", authority, "No Match found");
		}
	}

	/**
	 * A name that has several records in WoRMS or IRMNG with different authorships (a null name match
	 * description on a result must not throw), and a name absent from WoRMS (a plant).
	 */
	@Test
	public void testNamesWithOtherAuthorshipOrAbsent() throws SourceAuthorityException {
		SciNameSourceAuthority worms = new SciNameSourceAuthority(EnumSciNameSourceAuthority.WORMS);
		SciNameSourceAuthority irmng = new SciNameSourceAuthority(EnumSciNameSourceAuthority.IRMNG);
		assertNotCompliant("Quercus alba L.", worms, "No Match found");
		assertNotCompliant("Eucalyptus camaldulensis", worms, "Non-Exact match [Eucalyptus camaldulensis Dehnh.]");
		assertNotCompliant("Eucalyptus camaldulensis", irmng, "Non-Exact match [Eucalyptus camaldulensis Dehnh.]");
		assertNotCompliant("Quercus alba L.", irmng, "Non-Exact match");
	}

	@Test
	public void testEmptyNameIsInternalPrerequisitesNotMet() throws SourceAuthorityException {
		SciNameSourceAuthority col = new SciNameSourceAuthority("CatalogOfLife:Latest");
		for (String empty : new String[] { null, "", "  " }) {
			DQResponse<ComplianceValue> result = DwCSciNameDQ.validationScientificnameFound(empty, col);
			assertEquals(ResultState.INTERNAL_PREREQUISITES_NOT_MET, result.getResultState());
			assertFalse(SciNameUtils.isEmpty(result.getComment()));
		}
	}
}
