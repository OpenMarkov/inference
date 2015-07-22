package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.*;
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.MulticriteriaOptions;
import org.openmarkov.core.inference.TemporalOptions;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.CostEffectiveness;
import org.openmarkov.core.model.network.*;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Created by Jorge on 13/07/2015.
 */
public class VECostEffectiveness extends CostEffectiveness {

    private VariableEliminationCore variableEliminationCore = null;

    // ** OUTPUTS OF THE RESOLUTION PHASE **//
    private HashMap<Variable, Potential> strategy;
    private TablePotential globalUtility;

    /**
     * It indicates if it is allowed to use coalescence in the Interventions obtained from the evaluation
     */
    protected boolean useCoalescedInterventions;
    /**
     * @param probNet The network used in the inference
     * @throws NotEvaluableNetworkException
     */
    public VECostEffectiveness(ProbNet probNet, EvidenceCase evidence) throws NotEvaluableNetworkException {
        super(probNet);
        this.probNet = probNet;
        this.pNESupport = this.probNet.getPNESupport();
        setConditioningVariables(new ArrayList<Variable>());
        useCoalescedInterventions = true;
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
            evidence.extendEvidence(probNet);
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
        probNet = ProbNetOperations.convertNumericalVariablesToFS(probNet, evidence);

        //7. Absorb the utility nodes having children into their children.
        if (!probNet.hasConstraint(OnlyChanceNodes.class)) {
            probNet = BasicOperations.removeSuperValueNodes(probNet, null, false, true,
                    null);
            //replaceDecisionsByChanceNodesWithPolicies(probNet, null);
        }

        //8. Project the tables and build the Markov decision network.
        ProbNet markovNetworkInference = ProjectTablesAndBuildMarkovDecisionNetwork(probNet, getPreResolutionEvidence());

        //9. Invoke variable elimination; variables to eliminate: all in the Markov decision network except those in observable variables
        InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence());
        try {
            completeStrategyWithUniformPoliciesIfNecessary();
        } catch (IncompatibleEvidenceException e) {
            e.printStackTrace();
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }



        /*
        // TODO - Moviendo este método
		this.globalUtility = runFullAnalysis(expandedNetwork, this.evidence);

		this.interventions = createInterventions(globalUtility);
		this.frontierInterventions = calculateFrontierInterventions(interventions);
		this.frontierInterventions = calculateICERsOfFrontier(this.frontierInterventions);
         */

    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public Potential getExpectedUtilities(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getGlobalUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getGlobalUtility();
    }

    @Override
    public Map<Variable, TablePotential> getProbsAndUtilities() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public Map<Variable, TablePotential> getProbsAndUtilities(List<Variable> variablesOfInterest) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getJointProbability(List<Variable> variables) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    // TODO - Extract this method to an utility class (eg. Operations)
    private ProbNet ProjectTablesAndBuildMarkovDecisionNetwork(ProbNet network, EvidenceCase evidence) {
        ProbNet markovNetworkInference = null;
        List<TablePotential> projectedTablePotentials;
        try {
            projectedTablePotentials = network.tableProjectPotentials(evidence);
            markovNetworkInference = network.getMarkovDecisionNetwork(projectedTablePotentials); //,purpose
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
        List<List<Variable>> variablesToEliminate2 = BasicOperations.calculatePartialOrder(probNet);
        //TODO: eliminate the observable variables (DANs)

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(network, new ArrayList<Variable>(),evidence.getVariables(),conditioningVariables,variablesToEliminate);

        try {
            variableEliminationCore = new VariableEliminationCore(network,heuristic,variablesToEliminate2);
        } catch (NotEvaluableNetworkException e) {
            e.printStackTrace();
        }


        //List<Variable> orderOfDecisions = network.getPartialOrder().getAnAdmissibleOrderOfDecisions();
        List<Variable> orderOfDecisions = BasicOperations.getAnAdmissibleOrderOfDecisions(network);

        if (variableEliminationCore != null) {
            try {
/*               variableEliminationCore.performVariableElimination(new ArrayList<Variable>(),
                        evidence,
                        conditioningVariables,
                        network, true, orderOfDecisions);*/
                variableEliminationCore.performVariableElimination();
            } catch (UnexpectedInferenceException e) {
                e.printStackTrace();
            }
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
