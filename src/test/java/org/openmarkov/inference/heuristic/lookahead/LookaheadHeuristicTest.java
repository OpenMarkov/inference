/*
 * Copyright (c) CISIAD, UNED, Spain,  2019. Licensed under the GPLv3 licence
 * Unless required by applicable law or agreed to in writing,
 * this code is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OF ANY KIND.
 */
package org.openmarkov.inference.heuristic.lookahead;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openmarkov.core.action.core.RemoveNodeEdit;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.testTags.TestSpeed;
import org.openmarkov.inference.testutils.TestNetworks;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the lookahead elimination heuristics (LookaheadMinFill
 * and LookaheadMinCliqueSize).
 *
 * @author Manuel Arias
 */
public class LookaheadHeuristicTest {

	// --- LookaheadMinFill ---

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinFillEliminatesAllChain() {
		ProbNet probNet = TestNetworks.buildChain3();
		LookaheadMinFill heuristic = new LookaheadMinFill(probNet, allVariables(probNet));

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(3, order.size(), "Should eliminate all 3 chain variables");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinFillChainStartsAtExtreme() {
		ProbNet probNet = TestNetworks.buildChain3();
		LookaheadMinFill heuristic = new LookaheadMinFill(probNet, allVariables(probNet));

		Variable first = heuristic.getVariableToDelete();
		assertNotNull(first);
		assertTrue(first.getName().equals("A") || first.getName().equals("C"),
				"In a chain, lookahead should also start with an extreme node");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinFillDiamond() {
		ProbNet probNet = TestNetworks.buildDiamond();
		LookaheadMinFill heuristic = new LookaheadMinFill(probNet, allVariables(probNet));

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(4, order.size(), "Should eliminate all 4 diamond variables");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinFillAsia() {
		ProbNet probNet = TestNetworks.buildAsia();
		LookaheadMinFill heuristic = new LookaheadMinFill(probNet, allVariables(probNet));

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(8, order.size(), "Should eliminate all 8 Asia variables");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinFillCustomDepthAndBeam() {
		ProbNet probNet = TestNetworks.buildDiamond();
		LookaheadMinFill heuristic = new LookaheadMinFill(probNet, allVariables(probNet), 3, 2);

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(4, order.size(), "Should eliminate all variables with custom depth/beam");
	}

	// --- LookaheadMinCliqueSize ---

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinCliqueSizeEliminatesAllChain() {
		ProbNet probNet = TestNetworks.buildChain3();
		LookaheadMinCliqueSize heuristic = new LookaheadMinCliqueSize(probNet, allVariables(probNet));

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(3, order.size(), "Should eliminate all 3 chain variables");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinCliqueSizeAsia() {
		ProbNet probNet = TestNetworks.buildAsia();
		LookaheadMinCliqueSize heuristic = new LookaheadMinCliqueSize(probNet, allVariables(probNet));

		List<String> order = eliminateAll(heuristic, probNet);
		assertEquals(8, order.size(), "Should eliminate all 8 Asia variables");
	}

	@Tag(TestSpeed.FAST)
	@Test
	public void testLookaheadMinCliqueSizeChainStartsAtExtreme() {
		ProbNet probNet = TestNetworks.buildChain3();
		LookaheadMinCliqueSize heuristic = new LookaheadMinCliqueSize(probNet, allVariables(probNet));

		Variable first = heuristic.getVariableToDelete();
		assertNotNull(first);
		assertTrue(first.getName().equals("A") || first.getName().equals("C"),
				"In a chain, lookahead should also start with an extreme node");
	}

	// --- Helpers ---

	private List<List<Variable>> allVariables(ProbNet probNet) {
		List<List<Variable>> result = new ArrayList<>();
		result.add(new ArrayList<>(probNet.getVariables()));
		return result;
	}

	private List<String> eliminateAll(EliminationHeuristic heuristic, ProbNet probNet) {
		List<String> order = new ArrayList<>();
		Variable variable = heuristic.getVariableToDelete();
		while (variable != null) {
			order.add(variable.getName());
			RemoveNodeEdit edit = new RemoveNodeEdit(probNet, probNet.getNode(variable));
			heuristic.afterEditExecutes(edit);
			variable = heuristic.getVariableToDelete();
		}
		return order;
	}
}
