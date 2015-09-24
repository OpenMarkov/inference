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
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.GlobalCEA;
import org.openmarkov.core.model.network.*;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.heuristic.timeSliceElimination.TimeSliceElimination;
import org.openmarkov.inference.tasks.TaskUtilities;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Created by Jorge on 13/07/2015.
 */
public class VEGlobalCEA extends GlobalCEA {

    private VariableEliminationCore variableEliminationCore = null;

    /**
     * @param probNet a symmetric network having at least two criteria (and usually decisions and utility nodes)
     * @throws NotEvaluableNetworkException
     */
    public VEGlobalCEA(ProbNet probNet) throws NotEvaluableNetworkException, IncompatibleEvidenceException {
        this(probNet, new EvidenceCase());
    }

    /**
     * @param network a symmetric network having at least two criteria (and usually decisions and utility nodes)
     * @param preResolutionEvidence pre-resolution evidence
     * @throws NotEvaluableNetworkException
     */
    public VEGlobalCEA(ProbNet network, EvidenceCase preResolutionEvidence) throws NotEvaluableNetworkException, IncompatibleEvidenceException {
        super(network);
        setPreResolutionEvidence(new EvidenceCase(preResolutionEvidence));;
        pNESupport = this.probNet.getPNESupport();
        setConditioningVariables(new ArrayList<Variable>());

        setHeuristicFactory(new HeuristicFactory() {
            @Override
                         public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
               return new SimpleElimination(probNet, variables);
               // return  new FileElimination(probNet,variables,"C:\\Temp\\variablesToEliminate.txt");
            }
        });

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);

        checkNetworkConsistency();
        checkEvidenceConsistency();

        probNet = TaskUtilities.expandNetwork(probNet,isTemporal);
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet, getPreResolutionEvidence());
        probNet = TaskUtilities.applyTransitionTime(probNet,isTemporal);
        probNet = TaskUtilities.applyDiscounts(probNet, isTemporal);
        probNet = TaskUtilities.scaleUtilitiesCostEffectiveness(probNet);
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet, getPreResolutionEvidence());
        probNet = TaskUtilities.removeSuperValueNodes(probNet, getPreResolutionEvidence());

        ProbNet markovNetworkInference = TaskUtilities.ProjectTablesAndBuildMarkovDecisionNetwork(probNet, getPreResolutionEvidence());

        List<Node> emptyProbNodes = new ArrayList<>();

        for (Node node : probNet.getNodes(NodeType.CHANCE)) {
            List<Potential> utilityPotentials = new ArrayList<>();
            List<Potential> probPotentials = new ArrayList<>();
            for (Potential potential : node.getPotentials()) {
                if (potential.getPotentialRole() == PotentialRole.UTILITY) {
                    utilityPotentials.add(potential);
                } else {
                    probPotentials.add(potential);
                }
            }
            if (probPotentials != null && probPotentials.isEmpty()) {
                emptyProbNodes.add(node);
            }
        }

        InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence());
        // TODO: unscaling is needed as the potentials are the original ones.
        probNet = TaskUtilities.unscaleUtilitiesCostEffectiveness(probNet);
    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility().interventions[0];
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getOptimizedPolicy(decisionVariable);
    }

    @Override
    public TablePotential getGlobalUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility();
    }

    @Override
    public TablePotential getProbability() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getProbability();
    }

    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility();
    }

    @Override
    public HashMap<Variable, TablePotential> getPosteriorValues() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    private void InvokeVariableEliminationCore(ProbNet network, EvidenceCase evidence) {
        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = probNet.getChanceAndDecisionVariables();
        //TODO: eliminate the observable variables (DANs)

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(network, new ArrayList<Variable>(), evidence.getVariables(),
                conditioningVariables, variablesToEliminate);

        try {
            variableEliminationCore = new VariableEliminationCore(network,heuristic, true);
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }
    }

    /**
     * Creates an heuristic associated to <code>network</code>
     *
     * @param markovNetworkInference <code>MarkovDecisionNetwork</code>
     * @param queryVariables <code>List<Variable></code>
     * @param evidenceVariables <code>List<Variable></code>
     * @param conditioningVariables <code>List<Variable></code>
     * @param variablesToEliminate <code>List<Variable></code>
     * @return <code>EliminationHeuristic</code>
     */
    protected EliminationHeuristic heuristicFactory(ProbNet markovNetworkInference,
                                                    List<Variable> queryVariables, List<Variable> evidenceVariables,
                                                    List<Variable> conditioningVariables, List<Variable> variablesToEliminate) {
        List<List<Variable>> projectedOrderVariables = BasicOperations.projectPartialOrder(
                this.probNet, queryVariables, evidenceVariables, conditioningVariables, variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);
    }



}
