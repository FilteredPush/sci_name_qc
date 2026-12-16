package org.filteredpush.qc.sciname;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

/**
 * Tests of DirtyNameCleaner (offline): cleanup of dirty names for the command line batch lookup (-f --dirty).
 * The examples are from transcriptions of historical bird catalogs.
 */
public class TestDirtyNameCleaner {

	private static DirtyNameCleaner.CleanedName clean(String name) {
		return DirtyNameCleaner.clean(name, "");
	}

	private static void assertClean(String input, String name, String authorship) {
		DirtyNameCleaner.CleanedName c = clean(input);
		assertTrue(input + ": " + c.getNotesAsString(), c.isLookup());
		assertEquals(input, name, c.getScientificName());
		assertEquals(input, authorship, c.getAuthorship());
	}

	private static void assertNotLookedUp(String input) {
		DirtyNameCleaner.CleanedName c = clean(input);
		assertFalse(input + " -> " + c.getScientificName(), c.isLookup());
	}

	private static boolean hasAlternative(DirtyNameCleaner.CleanedName c, String name, String authorship) {
		for (DirtyNameCleaner.Reading reading : c.getAlternatives()) {
			if (reading.getScientificName().equals(name) && reading.getAuthorship().equals(authorship)) {
				return true;
			}
		}
		return false;
	}

	@Test
	public void testCapitalizedEpithet() {
		DirtyNameCleaner.CleanedName c = clean("Gallinago Wilsoni Bon.");
		assertEquals("Gallinago wilsoni", c.getScientificName());
		assertEquals("Bon.", c.getAuthorship());
		assertTrue(hasAlternative(c, "Gallinago", "Wilsoni Bon."));

		assertClean("Larus Bonapartii Sw. & Rich.", "Larus bonapartii", "Sw. & Rich.");
		assertClean("Dendroica Blackburniæ", "Dendroica blackburniae", "");
		assertClean("Icterus Baltimore (Daud.[?])", "Icterus baltimore", "(Daud.)");
		assertClean("Icterus Baltimore", "Icterus baltimore", "");
		assertClean("Myiodioctes Canadensis Aud.", "Myiodioctes canadensis", "Aud.");
		assertClean("Siptornis D'Orbignii (Reichenb.)", "Siptornis dorbignii", "(Reichenb.)");

		// a genus with its author, without a year: the reading as given is an alternative
		c = clean("Palumbus — Kaup");
		assertEquals("Palumbus kaup", c.getScientificName());
		assertTrue(hasAlternative(c, "Palumbus", "Kaup"));

		// transposed
		c = clean("Pavonina Balearica[?]");
		assertTrue(hasAlternative(c, "Balearica pavonina", ""));
	}

	@Test
	public void testAuthorshipInName() {
		assertClean("Mergus serrator Linn.", "Mergus serrator", "Linn.");
		assertClean("Philohela minor Gray", "Philohela minor", "Gray");
		assertClean("Sialia sialis (L.)", "Sialia sialis", "(L.)");
		assertClean("Plectrophanes nivalis Meyer", "Plectrophanes nivalis", "Meyer");
		assertClean("Tinamus major (Gmel.).", "Tinamus major", "(Gmel.)");
		assertClean("Tinamus ? subcristatus (Cab.", "Tinamus subcristatus", "(Cab.)");
		assertClean("Pluvialis apricarius apricarius (L.", "Pluvialis apricarius apricarius", "(L.)");
		assertClean("Pternistes afer castaneiventer Gunning & R'bts[?]", "Pternistes afer castaneiventer", "Gunning & R'bts");
		assertClean("Leptoptila chlorauchenia Gigl & Salvad.", "Leptoptila chlorauchenia", "Gigl & Salvad.");
		assertClean("Dendroica coronata Gray[?].", "Dendroica coronata", "Gray.");
		// a genus with its author and year: the author is not taken for an epithet
		assertClean("Mergus Linnaeus, 1758", "Mergus", "Linnaeus, 1758");
	}

	@Test
	public void testGivenAuthorshipKept() {
		DirtyNameCleaner.CleanedName c = DirtyNameCleaner.clean("Mergus serrator Linn.", "Linnaeus, 1758");
		assertEquals("Mergus serrator", c.getScientificName());
		assertEquals("Linnaeus, 1758", c.getAuthorship());
	}

	@Test
	public void testUncertaintyLigaturesAndMarks() {
		assertClean("Ægiothus[?]", "Aegiothus", "");
		assertClean("Pyrrula[?] ?", "Pyrrula", "");
		assertClean("cf. Mergus serrator (?)", "Mergus serrator", "");
		assertClean("Mergus sp.", "Mergus", "");
		assertClean("Dinornithiformes sp.?", "Dinornithiformes", "");
		assertClean("Mormon (sp:?)", "Mormon", "");
		assertClean("Cataractes[?] ringvia[?", "Cataractes ringvia", "");
		assertClean("Hirundo lunifrons[?", "Hirundo lunifrons", "");
		assertClean("Agelæus phœniceus", "Agelaeus phoeniceus", "");
		assertClean("Nandá[?] ?", "Nanda", "");
		assertClean("Anthus —", "Anthus", "");
		assertClean("Rallidae.", "Rallidae", "");
		assertClean("Agelaius Scolecophagus cyanocephalus.", "Agelaius scolecophagus cyanocephalus", "");
		assertClean("Quiscalus quiscula (juv.)", "Quiscalus quiscula", "");
		assertClean("(Fringillian[?])", "Fringillian", "");
		assertClean("Struthio (? australis Gurney)", "Struthio australis", "Gurney");
	}

	@Test
	public void testAnnotations() {
		assertClean("Discarded. Harelda glacialis", "Harelda glacialis", "");
		assertClean("Harelda glacialis Discarded", "Harelda glacialis", "");
		assertClean("Colymbus torquatus Brünn. DISCARDED", "Colymbus torquatus", "Brünn.");
		assertClean("Bernicla Discarded", "Bernicla", "");
		assertClean("[struck: Dafila acuta]", "Dafila acuta", "");
		assertClean("[struck: Cinclus mexicanus unicolor Bp.]", "Cinclus mexicanus unicolor", "Bp.");
		assertClean("Callipepla squamata illegible] castanogaster Brewst.", "Callipepla squamata castanogaster", "Brewst.");
		assertTrue(clean("Discarded Mareca Americana").getNotesAsString().contains("discarded"));
	}

	@Test
	public void testAbbreviatedEpithet() {
		assertClean("Dendragapus o. obscurus (Say).", "Dendragapus obscurus obscurus", "(Say)");
		assertClean("Mergus s. serrator", "Mergus serrator serrator", "");
		assertClean("Chlidonias n surinamensis", "Chlidonias surinamensis", "");
		assertClean("Larus a. smithsonianus", "Larus smithsonianus", "");
	}

	@Test
	public void testMoreThanOneName() {
		DirtyNameCleaner.CleanedName c = clean("Chrysomitris tristis Bon. Passerella iliaca");
		assertEquals("Chrysomitris tristis", c.getScientificName());
		assertEquals("Bon.", c.getAuthorship());
		assertTrue(hasAlternative(c, "Passerella iliaca", ""));

		c = clean("Ortyx virginianus Dendroeca[?] pennsylvanica[?");
		assertEquals("Ortyx virginianus", c.getScientificName());
		assertTrue(hasAlternative(c, "Dendroeca pennsylvanica", ""));

		c = clean("Podiceps Holbölli Reinh. griseigena Bodd.");
		assertEquals("Podiceps holbolli", c.getScientificName());
		assertTrue(hasAlternative(c, "Podiceps griseigena", "Bodd."));

		c = clean("Agelaius Scolecophagus cyanocephalus");
		List<DirtyNameCleaner.Reading> alternatives = c.getAlternatives();
		assertTrue(hasAlternative(c, "Scolecophagus cyanocephalus", ""));
		assertTrue(hasAlternative(c, "Agelaius cyanocephalus", ""));
		assertFalse(alternatives.isEmpty());

		c = clean("Aj aia[?] ajaja");
		assertTrue(hasAlternative(c, "Ajaia ajaja", ""));
	}

	@Test
	public void testQuotesAndCase() {
		assertClean("\"Mergus serrator\"", "Mergus serrator", "");
		assertClean("“Mergus serrator”,", "Mergus serrator", "");
		assertClean("MERGUS SERRATOR", "Mergus serrator", "");
		assertClean("mergus serrator", "Mergus serrator", "");
	}

	@Test
	public void testNotNames() {
		assertNotLookedUp("Discarded");
		assertNotLookedUp("Unknown");
		assertNotLookedUp("Unidentified");
		assertNotLookedUp("Blank.");
		assertNotLookedUp("Blank[?]");
		assertNotLookedUp("Feb[?]");
		assertNotLookedUp("[?]");
		assertNotLookedUp("");
		assertNotLookedUp("Species ?");
		assertNotLookedUp("Passerine sp.?");
		assertNotLookedUp("3 Swallows");
		assertNotLookedUp("Long-legged Duck[?]");
		assertNotLookedUp("Large bird[?]");
		assertNotLookedUp("Small Birds[? ?");
		assertNotLookedUp("Several[?] Birds");
		assertNotLookedUp("Sea Bird[?]");
		assertNotLookedUp("Gallinaceous birds");
		assertNotLookedUp("Species of Ardeinae[?]");
		assertNotLookedUp("DISCARDED Fulmar[?]".replace("Fulmar", "Small Bird"));
		assertNotLookedUp("Wilson's Snipe");
		assertNotLookedUp("Mr Allen[?] [illegible] [illegible] [illegible] the[?] [illegible] specimens[?]");
		// epithets without a genus
		assertNotLookedUp("Discarded. hudsonius");
		assertNotLookedUp("Discarded tristis Cab.");
		assertNotLookedUp("Discarded. arctica");
		assertNotLookedUp("Discarded. cucullatus Reich.");

		assertTrue(clean("Helminthophaga celata").isLookup());
		assertTrue(clean("Quinquedula").isLookup());
		assertTrue(clean("Fulmar[?]").isLookup());
	}

	@Test
	public void testCleanNameUnchanged() {
		DirtyNameCleaner.CleanedName c = DirtyNameCleaner.clean("Pyranga rubra", "(Linnaeus, 1758)");
		assertEquals("Pyranga rubra", c.getScientificName());
		assertEquals("(Linnaeus, 1758)", c.getAuthorship());
		assertFalse(c.isChanged());
		assertEquals("", c.getNotesAsString());
		assertTrue(c.getAlternatives().isEmpty());
	}
}
