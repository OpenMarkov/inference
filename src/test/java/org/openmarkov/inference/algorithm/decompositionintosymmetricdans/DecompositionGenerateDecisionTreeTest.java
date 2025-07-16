package org.openmarkov.inference.algorithm.decompositionintosymmetricdans;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.DecompositionGenerateDecisionTree;

public class DecompositionGenerateDecisionTreeTest {
	
	
	@Test
	public void testOnlyTwoUtilitySV() {
			
		testNetworkEvaluation("only-two-utility-sv", 5);
	}

	private void testNetworkEvaluation(String string, double eu) {
		// TODO Auto-generated method stub
		DecompositionGenerateDecisionTree eval;
		
	}

}
