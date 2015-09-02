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
        this.probNet = probNet;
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
        boolean isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);

        //1. Check the consistency of the network and of the pre-resolution evidence.
        //TODO: check the consistency of the pre-resolution evidence.
        if (!isEvaluable(probNet)) {
            throw new NotEvaluableNetworkException("Not evaluable (VEResolution)");
        }

        //2. If the network has temporal nodes, expand the network to the specified horizon.
        if (isTemporal) {
            this.probNet = TemporalNetOperations.expandNetwork(probNet);
            this.pNESupport = this.probNet.getPNESupport();
        }

        //3. Extend the pre-resolution evidence (the post-resolution evidence is not taken into account)
        try {
            networkPreResolutionEvidence.extendEvidence(probNet);
        } catch (IncompatibleEvidenceException | InvalidStateException | WrongCriterionException e) {
            e.printStackTrace();
        }

        //4a. Apply transition time
        //TODO:check
        if(isTemporal) {
            TemporalNetOperations.applyTransitionTime(probNet);
        }

        //4b. If the network has temporal nodes, apply discounts.
        if (isTemporal) {
            TemporalNetOperations.applyDiscountToUtilityNodes(probNet);
        }

        //5. Scale each utility according to the corresponding criterion.
        if (probNet.getInferenceOptions().getMultiCriteriaOptions().getMulticriteriaType().
                equals(MulticriteriaOptions.Type.COST_EFFECTIVENESS)) {
            UtilityOperations.applyCEUtilityScaling(probNet);
        }

        //6. Discretize the non-observed numeric variables.
        probNet = ProbNetOperations.convertNumericalVariablesToFS(probNet, networkPreResolutionEvidence);

        //7. Absorb the utility nodes having children into their children.
        if (!probNet.hasConstraint(OnlyChanceNodes.class)) {
            probNet = BasicOperations.removeSuperValueNodes(probNet, null, false, true,
                    null);
            //replaceDecisionsByChanceNodesWithPolicies(probNet, null);
        }

        if (probNet.getNetworkType() == InfluenceDiagramType.getUniqueInstance()) {
            //8. Project the tables and build the Markov decision network.
            ProbNet markovNetworkInference = ProjectTablesAndBuildMarkovDecisionNetwork(probNet, getPreResolutionEvidence());
            //9. Invoke variable elimination; variables to eliminate: all in the Markov decision network
            InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence());
        }

        //TODO: 9. If it is an asymmetric DAN, invoke the algorithm for DANs.

        try {
            completeStrategyWithUniformPoliciesIfNecessary();
        } catch (IncompatibleEvidenceException e) {
            e.printStackTrace();
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }

    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getIntervention();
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

    // TODO - Extract this method to an utility class (eg. Operations)
    private ProbNet ProjectTablesAndBuildMarkovDecisionNetwork(ProbNet network, EvidenceCase evidence) {
        ProbNet markovNetworkInference = null;
        List<TablePotential> projectedTablePotentials;
        try {
            projectedTablePotentials = network.tableProjectPotentials(evidence);
            markovNetworkInference = network.buildMarkovDecisionNetwork(projectedTablePotentials); //,purpose
        } catch (NonProjectablePotentialException | WrongCriterionException e) {
            e.printStackTrace();
        }
        return markovNetworkInference;
    }

//    // TODO - Check this code. Call Core directly (not VEResolution)
//    protected TablePotential runAnalysis(ProbNet expandedNetwork, EvidenceCase evidence) {
//        TablePotential globalUtility = null;
//        try {
////			InferenceAlgorithm inferenceAlgorithm = new VariableElimination(expandedNetwork);
////            VEResolution inferenceAlgorithm = new VEResolution(expandedNetwork, evidence);
//
//			// set evidence
////			inferenceAlgorithm.setPreResolutionEvidence(evidence);
//
//            // set decisions and decision criteria as conditioning variables
////            inferenceAlgorithm.setConditioningVariables(getConditioningVariables(probNet));
//
//            // set heuristic for variable elimination
////            inferenceAlgorithm.setHeuristicFactory(new CostEffectivenessHeuristicFactory());
//
//            // Run inference
////			globalUtility = getGlobalUtility(expandedNetwork, inferenceAlgorithm);
////          globalUtility = inferenceAlgorithm.getGlobalUtility();
//
//            globalUtility = reorderVariables(globalUtility);
//
//        } catch (Exception e1) {
//            e1.printStackTrace();
//        }
//        return globalUtility;
//    }

//    // TODO - Check this code (@overrided)
//    private List<Variable> getConditioningVariables(ProbNet probNet)
//    {
//        List<Variable> conditioningVariables = new ArrayList<>();
//        try {
//            conditioningVariables.add(probNet.getVariable(DECISION_CRITERIA_VARIABLE));
//        } catch (NodeNotFoundException e) {
//            e.printStackTrace();
//        }
//        List<Node> decisionNodes = probNet.getNodes(NodeType.DECISION);
//        for (Node decisionNode : decisionNodes) {
//            if (!decisionNode.hasPolicy()) {
//                conditioningVariables.add(decisionNode.getVariable());
//            }
//        }
//        return conditioningVariables;
//    }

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
            variableEliminationCore = new VariableEliminationCore(network,heuristic);
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }
    }

    /**
     * Every decision not belonging to conditioning variables and with null
     * policy needs a uniform policy to be assigned.
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    private void completeStrategyWithUniformPoliciesIfNecessary() throws IncompatibleEvidenceException, UnexpectedInferenceException {

        List<Variable> decisionVariables = probNet.getVariables(NodeType.DECISION);
        List<Variable> conditioningVariables = this.getConditioningVariables();
        for (Variable decisionVariable : decisionVariables) {
            if (variableEliminationCore.getOptimizedPolicy(decisionVariable) == null
                    && !conditioningVariables.contains(decisionVariable)) {
                List<Variable> variables = new ArrayList<>();
                variables.add(decisionVariable);
                List<Node> parents = probNet.getNode(decisionVariable).getParents();
                for (Node parentNode : parents) {
                    variables.add(parentNode.getVariable());
                }
                strategy.put(decisionVariable, new TablePotential(variables,
                        PotentialRole.CONDITIONAL_PROBABILITY));
            }
        }
    }

    /**
     * Creates an heuristic associated to <code>network</code>
     *
     * @param markovNetworkInference
     *            <code>MarkovDecisionNetwork</code>
     * @param queryVariables
     *            <code>List<Variable></code>
     * @param evidenceVariables
     *            <code>List<Variable></code>
     * @param conditioningVariables
     *            <code>List<Variable></code>
     * @param variablesToEliminate
     *            <code>List<Variable></code>
     * @return <code>EliminationHeuristic</code>
     */
    protected EliminationHeuristic heuristicFactory(ProbNet markovNetworkInference,
                                                    List<Variable> queryVariables, List<Variable> evidenceVariables,
                                                    List<Variable> conditioningVariables, List<Variable> variablesToEliminate) {
	/*PartialOrder partialOrder = markovNetworkInference.getPartialOrder();
		List<List<Variable>> projectedOrderVariables = partialOrder.projectPartialOrder(
				queryVariables, evidenceVariables, conditioningVariables,variablesToEliminate);*/
        //PartialOrder partialOrder = markovNetworkInference.getPartialOrder();
        List<List<Variable>> projectedOrderVariables = BasicOperations.projectPartialOrder(
                this.probNet, queryVariables, evidenceVariables, conditioningVariables, variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);
    }



}
