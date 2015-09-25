/*
 * Copyright 2015 CISIAD, UNED, Spain
 *
 * Licensed under the European Union Public Licence, version 1.1 (EUPL)
 *
 * Unless required by applicable law, this code is distributed
 * on an "AS IS" basis, WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.tasks.VariableElimination;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.openmarkov.core.inference.tasks.Resolution;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.TemporalNetOperations;
import org.openmarkov.core.model.network.UtilityOperations;
import org.openmarkov.core.model.network.constraint.NoMixedParents;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.constraint.PNConstraint;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.type.BayesianNetworkType;
import org.openmarkov.core.model.network.type.InfluenceDiagramType;
import org.openmarkov.core.model.network.type.MIDType;
import org.openmarkov.core.model.network.type.NetworkType;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.tasks.TaskUtilities;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

/**
 * Task: resolution
 *
 * Input: a symmetric network (usually containing decisions and utility nodes)
 * Optional input: pre-resolution evidence (E), imposed policies,
 * and observable variables (O) [for the evaluation of DANs]
 *
 * Output: the global expected utility U(E,O), the probability P(E,O),
 * and the optimal policies (a table for each decision)
 *
 * @author mluque
 * @author fjdiez
 * @author marias
 *
 * @author jorgepmartin
 * @author artasom
 */

public class VEResolution extends Resolution {

    private VariableEliminationCore variableEliminationCore = null;
    private Potential optimizedPolicy = null;

    public Map<? extends Variable, ? extends Potential> getStrategy() throws UnexpectedInferenceException {
        return variableEliminationCore.getStrategy();
    }

    public TablePotential getGlobalUtility()
    		throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility();
    }

    @Override
    public TablePotential getProbability() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public HashMap<Variable, TablePotential> getPosteriorValues() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    public VEResolution(ProbNet network,
                        EvidenceCase preResolutionEvidence,
                        List<Variable> conditionningVariables)
            throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        this(network,preResolutionEvidence,conditionningVariables,true);
    }

    /**
     * @param network Probabilistic network to be resolved
     * @param preResolutionEvidence Pre-resolution evidence
     *
     * @throws NotEvaluableNetworkException
     *             Constructor
     * @throws UnexpectedInferenceException 
     * @throws IncompatibleEvidenceException 
     */
    public VEResolution(ProbNet network,
                        EvidenceCase preResolutionEvidence,
                        List<Variable> conditionningVariables,
                        boolean scaleUtilities)
    		throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        super(network);

        setPreResolutionEvidence(new EvidenceCase(preResolutionEvidence));
        this.pNESupport = this.probNet.getPNESupport();

        if (conditionningVariables != null) {
            setConditioningVariables(conditionningVariables);
        } else {
            setConditioningVariables(new ArrayList<Variable>());
        }

        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);

        checkNetworkConsistency();
        checkEvidenceConsistency();
        checkPoliciesConsistency();
        probNet = TaskUtilities.expandNetwork(probNet, isTemporal);
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet, getPreResolutionEvidence());
        //probNet = TaskUtilities.applyTransitionTime(probNet, isTemporal);
        //probNet = TaskUtilities.applyDiscounts(probNet, isTemporal);
        //if (scaleUtilities) {
            probNet = TaskUtilities.scaleUtilitiesUnicriterion(probNet);
        //}
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet, getPreResolutionEvidence());
        probNet = TaskUtilities.removeSuperValueNodes(probNet,getPreResolutionEvidence());
        ProbNet markovNetworkInference = TaskUtilities.ProjectTablesAndBuildMarkovDecisionNetwork(probNet, getPreResolutionEvidence());
        InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence());
        // TODO: unscaling is needed as the potentials are the original ones.
        //if (scaleUtilities) {
            //probNet = TaskUtilities.unscaleUtilitiesUnicriterion(probNet);
        //}
    }

    private void InvokeVariableEliminationCore(ProbNet network, EvidenceCase evidence) throws NotEvaluableNetworkException, UnexpectedInferenceException {
        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = probNet.getChanceAndDecisionVariables();
        //TODO: eliminate the observable variables (DANs)

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(network, new ArrayList<Variable>(),
        		evidence.getVariables(),conditioningVariables,variablesToEliminate);

        variableEliminationCore = new VariableEliminationCore(network, heuristic, false);
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getOptimizedPolicy(decisionVariable);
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

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException,
            UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

}