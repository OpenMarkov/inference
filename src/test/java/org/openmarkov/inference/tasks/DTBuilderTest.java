package org.openmarkov.inference.tasks;

import static org.junit.Assert.assertNotNull;

import org.junit.Before;
import org.junit.Test;
import org.openmarkov.core.exception.ParserException;
import org.openmarkov.core.model.decisiontree.DecisionTreeElement;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.inference.tasks.decisiontree.DTBuilder;
import org.openmarkov.io.probmodel.PGMXReader;

/**
 * Test of the task that creates a decision tree.
 *  
 * @author Manuel Arias
 */
public class DTBuilderTest {

	// Attributes
	private DTBuilder builder;
	
	@Test
	public void testBuildDecisionTree() {
		ProbNet probNet = readProbNet("ID-CEA-minimal.pgmx");
		assertNotNull(probNet);
		builder = new DTBuilder(probNet);
		DecisionTreeElement element = builder.getDecisionTree();
	}

	/**
	 * Reads a probNet from resources
	 * @param probNetName
	 * @return A probNet
	 * @throws Exception
	 */
	private ProbNet readProbNet(String probNetName) {
		ProbNet probNet = null;
		try {
			PGMXReader reader = new PGMXReader();  
			probNet = reader.loadProbNet(probNetName).getProbNet();
		} catch (Exception e) {
			System.err.println("Error reading network: " + probNetName);
			System.err.println(e.getMessage());
			System.err.println(e.getStackTrace());
		}
		return probNet;
	}

}
