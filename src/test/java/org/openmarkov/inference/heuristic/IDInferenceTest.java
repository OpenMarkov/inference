/*
 * Copyright (c) CISIAD, UNED, Spain,  2018. Licensed under the GPLv3 licence
 * Unless required by applicable law or agreed to in writing,
 * this code is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.heuristic;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

public class IDInferenceTest {
    
    //todo: Most code in here cannot even compile due to changes
    
    /*
    @Test
    public void testInfluenceDiagramsInference() throws IOException, ParserException {
        NetsRepository netsRepository = new NetsRepository();
        List<URL> influenceDiagramURLs = netsRepository.getNetworks(InfluenceDiagramType.getUniqueInstance());
        PGMXReader_0_2 reader = new PGMXReader_0_2();
        for (URL influenceDiagramURL : influenceDiagramURLs) {
            ProbNet influenceDiagram = null;
            try {
                influenceDiagram = reader.loadProbNet(influenceDiagramURL.getFile(), influenceDiagramURL.openStream());
            } catch (ParserException | IOException e) {
                System.err.println("Can not read network: " + influenceDiagramURL.getFile());
                fail();
            }
            List<Criterion> decisionCriteria = influenceDiagram.getDecisionCriteria();
            if (decisionCriteria.size() == 1) {
                //Convert to decision tree
                if (influenceDiagram.getNumNodes() < 10) {
                    DecisionTreeElement equivalentDT = DecisionTreeBuilder.buildDecisionTree(influenceDiagram);
                    assertNotNull(equivalentDT);
                }
                VariableElimination elimination = null;
                try {
                    elimination = new VariableElimination(influenceDiagram);
                    //Calculate expected utility with VariableElimination
                    TablePotential expectedUtility = elimination.getGlobalUtility();
                    assertNotNull(expectedUtility);
                } catch (NotEvaluableNetworkException e) {
                    System.err.println("Network " + influenceDiagramURL.getFile() + " is not evaluable with VariableElimination");
                    fail();
                } catch (Exception e) {
                    System.err.println("VariableElimination inference failed to calculate the expected utility for network: " + influenceDiagramURL.getFile());
                    fail();
                }
                //Calculate optimal strategy
                Intervention optimalStrategy = null;
                try {
                    optimalStrategy = elimination.getOptimalIntervention();
                } catch (Exception e) {
                    System.err.println("VariableElimination inference fails in: " + influenceDiagramURL.getFile());
                    fail();
                }
                assertNotNull(optimalStrategy);
            } else if (decisionCriteria.size() > 1) {
                //Assume it is cost -effectiveness, since there is no good way to know it
                try {
                    VariableEliminationCE varEliminationCE = new VariableEliminationCE(influenceDiagram, 0, Double.POSITIVE_INFINITY, influenceDiagram.getPNESupport());
                    //Calculate cost -effectiveness partition
                    Intervention intervention = varEliminationCE.getOptimalIntervention();
                    assertNotNull(intervention);
                } catch (NotEvaluableNetworkException e) {
                    System.err.println("Network " + influenceDiagramURL.getFile() + " is not evaluable with VariableEliminationCE");
                    fail(e.getMessage());
                } catch (Exception e) {
                    System.err.println("VariableEliminationCE inference fails in: " + influenceDiagramURL.getFile());
                    e.printStackTrace();
                    fail(e.getMessage());
                }
            }
        }
    }
    */
}
