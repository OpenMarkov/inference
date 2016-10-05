package org.openmarkov.inference.tasks;

import org.junit.Before;
import org.junit.Test;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.inference.tasks.decisiontree.DTBuilder;
import org.openmarkov.io.probmodel.PGMXReader;

public class DTBuilderTest {

	// Constants
	private final String probNetName = "";

	// Attributes
	private DTBuilder builder;
	
	private ProbNet probNet;
	
	@Before
	public void setUp() throws Exception {
		PGMXReader reader = new PGMXReader();  
		probNet = reader.loadProbNet(probNetName).getProbNet();
	}

	@Test
	public void testBuildDecisionTree() {
		
	}

}
