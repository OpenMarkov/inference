/*
* Copyright 2015 CISIAD, UNED, Spain
*
* Licensed under the European Union Public Licence, version 1.1 (EUPL)
*
* Unless required by applicable law, this code is distributed
* on an "AS IS" basis, WITHOUT WARRANTIES OF ANY KIND.
*/

package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.*;
import org.openmarkov.core.inference.tasks.CEPSA;
import org.openmarkov.core.model.network.*;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.inference.variableElimination.model.CEP;

import java.util.*;
import java.util.concurrent.*;

/**
 * Created by Jorge on 13/07/2015.
 */
public class VECEPSA extends CEPSA {

    private List<TablePotential> ceaResults;

    private EvidenceCase preResolutionEvidence;

    private Variable decision;

    private int progress;

    /**
     * @param network               a symmetric network having at least two criteria (and usually decisions and utility nodes)
     * @param preResolutionEvidence pre-resolution evidence
     * @throws NotEvaluableNetworkException
     */
    public VECEPSA(ProbNet network, Variable decision, EvidenceCase preResolutionEvidence, int numSimulations, boolean useMultithreading) throws NotEvaluableNetworkException, IncompatibleEvidenceException {
        super(network);
        long startTime = System.currentTimeMillis();
        this.preResolutionEvidence = preResolutionEvidence;
        this.decision = decision;

        List<TablePotential> results = new ArrayList<>();
        progress = 0;
        if (useMultithreading) {
            int numThreads = Runtime.getRuntime().availableProcessors();
            boolean success = false;
            while (!success && numThreads > 0) {
                ExecutorService executor = Executors.newFixedThreadPool(numThreads);
                List<Future<TablePotential>> list = new ArrayList<>();
                for (int i = 0; i < numSimulations; ++i) {
                    Simulation simulation = new Simulation(network);
                    list.add(executor.submit(simulation));
                }
                int simulationIndex = 0;
                try {
                    for (Future<TablePotential> result : list) {
                        results.add(result.get());
                        progress = simulationIndex * 100 / numSimulations;
                        simulationIndex++;
                    }
                    success = true;
                } catch (InterruptedException | ExecutionException e) {
                    System.out.println("WARNING: PSA failed with " + numThreads + " threads.");
                    e.printStackTrace();
                    System.out.println(e.getMessage());
                    results.clear();
                    numThreads /= 2;
                }
            }
            this.ceaResults = results;
            long endtTime = System.currentTimeMillis();
            System.out.println("TIME:" + (endtTime - startTime));
            progress = 100;
        } else {
            Map<Variable, List<Potential>> networkPotentials = new HashMap<>();
            for (Node node : probNet.getNodes()) {
                networkPotentials.put(node.getVariable(), node.getPotentials());
            }
            List<Node> sortedNodes = ProbNetOperations.sortTopologically(probNet);

            TemporalNetOperations.applyTransitionTime(probNet);
            for (int i = 0; i < numSimulations; ++i) {
                sampleNetworkPotentials(probNet);
                VECEADecision veceaDecision = null;
                try {
                    veceaDecision = new VECEADecision(probNet, decision, preResolutionEvidence);
                } catch (NotEvaluableNetworkException e) {
                    e.printStackTrace();
                } catch (IncompatibleEvidenceException e) {
                    e.printStackTrace();
                }
                TablePotential result = createCostEffectivenessTable(veceaDecision.getCEPs());
                results.add(result);
                progress = i * 100 / numSimulations;
            }
            progress = 100;
        }
    }

    public List<TablePotential> getCeaResults() {
        return this.ceaResults;
    }

    public int getProgress() {
        return progress;
    }

    private class Simulation implements Callable<TablePotential> {

        ProbNet probNet;

        public Simulation(ProbNet probNet) {
            super();
            this.probNet = probNet;
        }

        @Override
        public TablePotential call() throws Exception {
            sampleNetworkPotentials(probNet);
            TablePotential result = null;
            VECEADecision veceaDecision = null;
            try {
                veceaDecision = new VECEADecision(probNet, decision, preResolutionEvidence);
                result = createCostEffectivenessTable(veceaDecision.getCEPs());
//                result = veceaDecision.getGlobalUtility();
            } catch (NotEvaluableNetworkException e) {
                e.printStackTrace();
            } catch (IncompatibleEvidenceException e) {
                e.printStackTrace();
            }
            return result;
        }
    }

    private void sampleNetworkPotentials(ProbNet probNet) {
        for (Node node : probNet.getNodes()) {
            List<Potential> sampledPotentials = new ArrayList<>();
            for (Potential potential : node.getPotentials()) {
                sampledPotentials.add(potential.sample());
            }
            node.setPotentials(sampledPotentials);
        }

    }

    public TablePotential createCostEffectivenessTable(CEP[] ceps) {
        Variable ceCriteriaVariable = new Variable(
                "CECriteria",
                Criterion.CECriterion.Cost.toString(),
                Criterion.CECriterion.Effectiveness.toString());

        TablePotential costEffectivenessTable =
                new TablePotential(Arrays.asList(ceCriteriaVariable, decision), PotentialRole.UNSPECIFIED);

        int i = 0;
        for (CEP cep : ceps) {
            costEffectivenessTable.values[i] = cep.getCosts()[0];
            i++;
            costEffectivenessTable.values[i] = cep.getEffectivities()[0];
            i++;
        }
        return costEffectivenessTable;
    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getGlobalUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getProbability() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public HashMap<Variable, TablePotential> getPosteriorValues() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

//
//    private void sampleAndTableProject(List<Node> sortedNodes,
//                                       Map<Variable, List<Potential>> networkPotentials, EvidenceCase evidence)
//            throws NonProjectablePotentialException, WrongCriterionException {
//        List<TablePotential> projectedPotentials = new ArrayList<>();
//        for (Node node : sortedNodes) {
//            List<Potential> sampledProjectedPotentials = new ArrayList<>();
//            for (Potential originalPotential : networkPotentials.get(node.getVariable())) {
//                List<TablePotential> newProjectedPotentials = originalPotential.sample()
//                        .tableProject(evidence, null, projectedPotentials);
//                sampledProjectedPotentials.addAll(newProjectedPotentials);
//                projectedPotentials.addAll(newProjectedPotentials);
//            }
//            node.setPotentials(sampledProjectedPotentials);
//        }
//    }
//
//    private void sampleNetworkPotentials(ProbNet probNet) throws NonProjectablePotentialException, WrongCriterionException {
//        List<TablePotential> projectedPotentials = new ArrayList<>();
//        for (Node node : probNet.getNodes()) {
//            List<Potential> sampledProjectedPotentials = new ArrayList<>();
//            List<Potential> networkPotentials = probNet.getPotentials(node.getVariable());
//            for (Potential originalPotential : networkPotentials) {
//                Potential sampledPotential = originalPotential.sample();
//                sampledProjectedPotentials.add(sampledPotential);
//            }
//            node.setPotentials(sampledProjectedPotentials);
//        }
//    }
}
