/*
* Copyright 2015 CISIAD, UNED, Spain
*
* Licensed under the European Union Public Licence, version 1.1 (EUPL)
*
* Unless required by applicable law, this code is distributed
* on an "AS IS" basis, WITHOUT WARRANTIES OF ANY KIND.
*/

package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.InvalidStateException;
import org.openmarkov.core.exception.NonProjectablePotentialException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.exception.UnexpectedInferenceException;
import org.openmarkov.core.exception.WrongCriterionException;
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.MulticriteriaOptions;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.CostEffectiveness;
import org.openmarkov.core.inference.tasks.OptimalStrategy;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.TemporalNetOperations;
import org.openmarkov.core.model.network.UtilityOperations;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.type.InfluenceDiagramType;
import org.openmarkov.core.model.network.type.plugin.ProbNetType;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.tasks.TaskUtilities;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Created by Jorge on 13/07/2015.
 */
public class VEOptimalStrategy extends OptimalStrategy {

    private VariableEliminationCore variableEliminationCore = null;
    private EvidenceCase networkPreResolutionEvidence;

    // ** OUTPUTS OF THE RESOLUTION PHASE **//
    private HashMap<Variable, Potential> strategy;
    private TablePotential globalUtility;


    /**
     * @param probNet a network (usually containing decisions and utility nodes)
     * @throws NotEvaluableNetworkException
     */
    public VEOptimalStrategy(ProbNet probNet) throws NotEvaluableNetworkException {
        this(probNet, new EvidenceCase());
    }
    /**
     * @param probNet  a network (usually containing decisions and utility nodes)
     * @param preResolutionEvidence pre-resolution evidence
     * @throws NotEvaluableNetworkException
     */
    public VEOptimalStrategy(ProbNet probNet, EvidenceCase preResolutionEvidence) throws NotEvaluableNetworkException {
        super(probNet);
        this.probNet = probNet.copy();
        this.networkPreResolutionEvidence = new EvidenceCase(preResolutionEvidence);
        this.pNESupport = this.probNet.getPNESupport();
        setConditioningVariables(new ArrayList<Variable>());

        strategy = new HashMap<>();
        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);

        checkNetworkConsistency();
        checkEvidenceConsistency();
        probNet = TaskUtilities.expandNetwork(probNet, isTemporal);
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet, networkPreResolutionEvidence);

        probNet = TaskUtilities.applyTransitionTime(probNet, isTemporal);
        probNet = TaskUtilities.applyDiscounts(probNet, isTemporal);

        probNet = TaskUtilities.scaleUtilities(probNet);
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet, networkPreResolutionEvidence);

        probNet = TaskUtilities.removeSuperValueNodes(probNet, networkPreResolutionEvidence);

        //7. Absorb the utility nodes having children into their children.
        if (!probNet.hasConstraint(OnlyChanceNodes.class)) {
            probNet = BasicOperations.removeSuperValueNodes(probNet, null, false, true,
                    null);
            //replaceDecisionsByChanceNodesWithPolicies(probNet, null);
        }

        if (probNet.getNetworkType() == InfluenceDiagramType.getUniqueInstance()) {
            //8. Project the tables and build the Markov decision network.
            ProbNet markovNetworkInference = TaskUtilities.ProjectTablesAndBuildMarkovDecisionNetwork(probNet, networkPreResolutionEvidence);
            //9. Invoke variable elimination; variables to eliminate: all in the Markov decision network
            InvokeVariableEliminationCore(markovNetworkInference, networkPreResolutionEvidence);
        }

        //TODO: 9. If it is an asymmetric DAN, invoke the algorithm for DANs.
    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility().interventions[0];
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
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

    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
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
            variableEliminationCore = new VariableEliminationCore(network,heuristic, false);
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
