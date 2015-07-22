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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.InvalidStateException;
import org.openmarkov.core.exception.NodeNotFoundException;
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
import org.openmarkov.core.model.network.potential.operation.DiscretePotentialOperations;
import org.openmarkov.core.model.network.type.BayesianNetworkType;
import org.openmarkov.core.model.network.type.InfluenceDiagramType;
import org.openmarkov.core.model.network.type.MIDType;
import org.openmarkov.core.model.network.type.NetworkType;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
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

    /**
     * Indicates the state of the InferenceAlgorithm object. PRERESOLUTION
     * indicates that the network has been edited and is prepared for any query.
     * POSTRESOLUTION indicates that the policy of every decision in network has
     * been calculated, and therefore queries about posterior probabilities and
     * utilities are accepted.
     *
     */
    public enum InferenceState {
        PRERESOLUTION, POSTRESOLUTION
    }

    InferenceState inferenceState;

    private VariableEliminationCore variableEliminationCore = null;

    /**
     * This type is used when invoking method 'performInference'. Purpose of the
     * inference: STRATEGY_AND_MEU indicates the inference performed is aimed to
     * calculate the strategy and the global utility (maximum expected utility)
     * POSTERIOR_PROB indicates that the inference's objective is calculating
     * some posterior probability POSTERIOR_UTIL indicates that the inference's
     * objective is calculating some posterior utility EXPECTED_UTIL indicates
     * the inference performed is aimed to calculate the expected utilities of a
     * policy
     */
    public enum InferencePurpose {
        STRATEGY_AND_MEU, POSTERIOR_PROB, POSTERIOR_UTIL, EXPECTED_UTIL
    }

    // ** OUTPUTS OF THE RESOLUTION PHASE **//
    private HashMap<Variable, Potential> strategy;
    private TablePotential globalUtility;

    /** Set of network types where the algorithm can be applied. */
    //private List<NetworkType> networkTypesApplicable;

    /**
     * Set of additional constraints that the ProbNet must satisfy in
     * conjunction with the constraints typical of the network types. Its
     * initial value must be null, instead of an empty ArrayList<PNCconstraint>,
     * so that the method getRequiredConstraints of its child classes detect
     * when this property has not been initialized
     */
    //private List<PNConstraint> additionalConstraints;

    /**
     * It indicates if it is allowed to use coalescence in the Interventions obtained from the evaluation
     */
    protected boolean useCoalescedInterventions;

    /**
     * @return A new <code>ArrayList</code> of <code>PNConstraint</code>.
     */
    protected static List<PNConstraint> initializeAdditionalConstraints() {
        List<PNConstraint> constraints = new ArrayList<>();
        constraints.add(new NoMixedParents());
        return constraints;
    }

    /**
     * @return An <code>ArrayList</code> of <code>NetworkType</code> where the
     *         algorithm can be applied: Bayesian networks and influence
     *         diagrams.
     */
    protected static List<NetworkType> initializeNetworkTypesApplicable() {
        List<NetworkType> networkTypes = new ArrayList<>();
        networkTypes.add(BayesianNetworkType.getUniqueInstance());
        networkTypes.add(InfluenceDiagramType.getUniqueInstance());
        networkTypes.add(MIDType.getUniqueInstance());
        return networkTypes;
    }

    /**
     * @return An <code>ArrayList</code> of <code>NetworkType</code> where the
     *         algorithm can be applied: Bayesian networks and influence
     *         diagrams.
     */
/*    protected final List<NetworkType> getNetworkTypesApplicable() {

        if (networkTypesApplicable == null) {
            networkTypesApplicable = initializeNetworkTypesApplicable();
        }
        return networkTypesApplicable;
    }*/

    /**
     * @return The additional constraints. If it is null then it is initialized.
     */
/*    protected final Collection<PNConstraint> getAdditionalConstraints() {

        if (additionalConstraints == null) {
            additionalConstraints = initializeAdditionalConstraints();
        }
        return additionalConstraints;
    }*/

    @Override
    public boolean isEvaluable(ProbNet probNet) {
        boolean isApplicable = false;

        List<NetworkType> networkTypes = initializeNetworkTypesApplicable();

        // Check that there is a network type applicable equal to type of
        // probNet
        for (int i = 0; (i < networkTypes.size()) && !isApplicable; i++) {
            NetworkType auxType = networkTypes.get(i);
            isApplicable = (auxType == probNet.getNetworkType());
        }

        // Check that the probNet satisfies the specific constraints of the
        // algorithm
        if (isApplicable) {
            List<PNConstraint> additionalConstraints;
            additionalConstraints = initializeAdditionalConstraints();
            for (int i = 0; (i < additionalConstraints.size()) && isApplicable; i++) {
                isApplicable = additionalConstraints.get(i).checkProbNet(probNet);
            }
        }
        return isApplicable;
    }

    public Map<? extends Variable, ? extends Potential> getStrategy() {
        return variableEliminationCore.getStrategy();
    }

    public TablePotential getGlobalUtility() 
    		throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getGlobalUtility();
    }

    @Override
    public Map<Variable, TablePotential> getProbsAndUtilities() 
    		throws IncompatibleEvidenceException, UnexpectedInferenceException {
    	return variableEliminationCore.getProbsAndUtilities();
    }

    @Override
    public Map<Variable, TablePotential> getProbsAndUtilities(List<Variable> variablesOfInterest) 
    		throws IncompatibleEvidenceException, UnexpectedInferenceException {
    	return variableEliminationCore.getProbsAndUtilities(variablesOfInterest);
    }

    public TablePotential getJointProbability(List<Variable> interestVariables)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getJointProbability(interestVariables);
    }

    /**
     * @param network Probabilistic network to be resolved
     * @param evidence Pre-resolution evidence
     *
     * @throws NotEvaluableNetworkException
     *             Constructor
     * @throws UnexpectedInferenceException 
     * @throws IncompatibleEvidenceException 
     */
    public VEResolution(ProbNet network, EvidenceCase evidence) 
    		throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        super(network);
        this.probNet = network.copy();
        this.pNESupport = this.probNet.getPNESupport();
        //setInferenceStateAndInitializeStructures(InferenceState.PRERESOLUTION);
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
                equals(MulticriteriaOptions.Type.UNICRITERION)) {
            UtilityOperations.transformToUnicriterion(probNet);
        }

        //6. Discretize the non-observed numeric variables.
        probNet = ProbNetOperations.convertNumericalVariablesToFS(probNet, evidence);

        //7. Absorb the utility nodes having children into their children.
        if (!hasOnlyChanceNodes(network)) {
            probNet = BasicOperations.removeSuperValueNodes(network, null, false, true,
                    null);
            //replaceDecisionsByChanceNodesWithPolicies(probNet, null);
        }

        //8. Project the tables and build the Markov decision network.
        ProbNet markovNetworkInference = ProjectTablesAndBuildMarkovDecisionNetwork(probNet, getPreResolutionEvidence());
        //9. Invoke variable elimination; variables to eliminate: all in the Markov decision network except those in observable variables
        InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence());
        //TODO: should this step be moved to the core?
        completeStrategyWithUniformPoliciesIfNecessary();
    }

    private void InvokeVariableEliminationCore(ProbNet network, EvidenceCase evidence) {
        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = probNet.getChanceAndDecisionVariables();
        List<List<Variable>> variablesToEliminate2 = BasicOperations.calculatePartialOrder(probNet);
        //TODO: eliminate the observable variables (DANs)

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(network, new ArrayList<Variable>(),
        		evidence.getVariables(),conditioningVariables,variablesToEliminate);

        try {
            variableEliminationCore = new VariableEliminationCore(network, heuristic, variablesToEliminate2);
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

//    /**
//     * @param state
//     *            Sets the inference state and initialize the structures if the
//     *            state is 'PRERESOLUTION'
//     */
//    private void setInferenceStateAndInitializeStructures(InferenceState state) {
//
//        inferenceState = state;
//        switch (state) {
//            case PRERESOLUTION:
//                strategy = new HashMap<>();
//                globalUtility = null;
//                break;
//            default:
//                break;
//        }
//    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        return variableEliminationCore.getOptimizedPolicy(decisionVariable);
    }

//    private void replaceDecisionsByChanceNodesWithPoliciesPR(ProbNet probNet) {
//        // Change decision nodes by chance nodes whose probability potential
//        // is given by the corresponding policy
//        List<Node> decisions = probNet.getNodes(NodeType.DECISION);
//        for (Node decision : decisions) {
//            Variable varDecision = decision.getVariable();
//
//            //if ((informationalPredecessors == null) || (!informationalPredecessors.contains(varDecision))) {
//
//            Potential policy = getImposedPolicy(varDecision);
//            if (policy != null) {
//                List<Node> childrenOfDecision = probNet.getNode(varDecision).getChildren();
//                // Remove decision
//                probNet.removeNode(decision);
//                // Create a chance node for the same variable
//                Node decisionNode = probNet.addNode(varDecision, NodeType.CHANCE);
//
//                // Add the links to the children (chance) of decision node
//                for (Node child : childrenOfDecision) {
//                    NodeType type = child.getNodeType();
//                    if (type == NodeType.CHANCE || type == NodeType.UTILITY) {
//                        try {
//                            probNet.addLink(varDecision, child.getVariable(), true);
//                        } catch (NodeNotFoundException e) {
//                            e.printStackTrace();
//                        }
//                    }
//                }
//
//                // Incoming Links for the variable
//                List<Variable> domainPolicy = policy.getVariables();
//                domainPolicy.remove(varDecision);
//                for (Variable varInDomain : domainPolicy) {
//                    try {
//                        probNet.addLink(varInDomain, varDecision, true);
//                    } catch (NodeNotFoundException e) {
//                        e.printStackTrace();
//                    }
//                }
//
//                List<Potential> potentials = decisionNode.getPotentials();
//                if (potentials != null) {
//                    for (Potential potential : potentials) {
//                        decisionNode.removePotential(potential);
//                    }
//                }
//
//                // Potential probability for the variable
//                probNet.addPotential(policy);
//            }
//            //}
//        }
//    }


//    /**
//     * @param decision A decision variable
//     * @return the policy existing for the decision. It can be (1) an imposed
//     *         policy, or (2) a policy calculated when the network was
//     *         evaluated.
//     */
//    private Potential getCurrentPolicy(Variable decision) {
//        Potential policy = getImposedPolicy(decision);
//        if (policy == null) {
//            policy = strategy.get(decision);
//        }
//        return policy;
//    }

    /**
     * @param network A probabilistic network
     * @return True if the network has only chance nodes.
     */
    private static boolean hasOnlyChanceNodes(ProbNet network) {

        return network.hasConstraint(OnlyChanceNodes.class);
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
                this.probNet,queryVariables, evidenceVariables, conditioningVariables,variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);
    }

//    /**
//     * @throws IncompatibleEvidenceException
//     *             Resolves the network: Computes the optimized policies and the
//     *             global utility. The new state is POSTRESOLUTION.
//     * @throws UnexpectedInferenceException
//     */
//    private void resolveNetwork() throws WrongCriterionException, IncompatibleEvidenceException,
//            UnexpectedInferenceException {
//
//        resolveNetwork(InferencePurpose.STRATEGY_AND_MEU);
//    }

//    /**
//     * @throws IncompatibleEvidenceException
//     *             Resolves the network: Computes the optimized policies and the
//     *             global utility. The new state is POSTRESOLUTION.
//     * @throws UnexpectedInferenceException
//     */
//    private void resolveNetwork(InferencePurpose purpose) throws WrongCriterionException,
//            IncompatibleEvidenceException, UnexpectedInferenceException {
//
//        ProbNet reducedProbNet = null;
//
//        //TODO: commented here. Below only the part related to resolution
//        //ProbNet reducedProbNet = constructCooperPolicyNetwork(probNet, null, null, null);
//
//        // In Bayesian networks we do nothing: use the original network
//        if (!hasOnlyChanceNodes(probNet)) {
//            reducedProbNet = BasicOperations.removeSuperValueNodes(probNet, null, false, true,null);
//            replaceDecisionsByChanceNodesWithPoliciesPR(reducedProbNet); //I.P. null always
//        }
//
//        //if (purpose == InferencePurpose.STRATEGY_AND_MEU) {
//        this.globalUtility = performInference(reducedProbNet, purpose,
//                new ArrayList<Variable>(), new EvidenceCase(getPreResolutionEvidence()));
//        //}
//
//        inferenceState = InferenceState.POSTRESOLUTION;
//    }

    /**
     * This method has been designed to be used in both states: PRERESOLUTION
     * and POSTRESOLUTION. It implements the basic variable elimination scheme.
     * In PRESOLUTION state it computes the optimized policies and the global
     * utility. In POSTRESOLUTION state it calculates the posterior
     * probabilities and utilities.
     *
     * @param network A probabilistic network to perform inference in
     * @param purpose The purpose (to be removed)
     * @param queryVariables <code>List<Variable></code>
     * @param evidence The evidence
     */
    protected TablePotential performInference(ProbNet network, InferencePurpose purpose,
                                              List<Variable> queryVariables, EvidenceCase evidence)
            throws UnexpectedInferenceException, IncompatibleEvidenceException {

        ProbNet markovNetworkInference;
        ProbNet prunedProbNet;
        List<TablePotential> projectedTablePotentials;
        TablePotential posteriorProbOrUtil;
        //TablePotential posteriorUtility = null;
        List<Variable> informationalPredecessors = null;

        //boolean isPurposeStrategyAndMEU = purpose == InferencePurpose.STRATEGY_AND_MEU;
           /* if (purpose == InferencePurpose.EXPECTED_UTIL) {
            informationalPredecessors =
                    ProbNetOperations.getInformationalPredecessors(network, queryVariables.get(0));
        }else if (isPurposeStrategyAndMEU) {*/
        strategy = new HashMap<>();
        //}

        //      if (inferenceState == InferenceState.PRERESOLUTION) {
        prunedProbNet = network;
/*        } else {// POSTRESOLUTION:
            List<Variable> utilityVariables = (purpose == InferencePurpose.POSTERIOR_UTIL) ? queryVariables
                    : null;

            network = constructCooperPolicyNetwork(network, purpose, informationalPredecessors,
                    utilityVariables);
            // TODO Study how to prune the influence diagram when we want to
            // calculate a posterior utility of a utility node.

            List<Variable> queryVariablesForPrune = (purpose != InferencePurpose.EXPECTED_UTIL) ? queryVariables
                    : null;

            prunedProbNet = (purpose == InferencePurpose.POSTERIOR_PROB) ? ProbNetOperations
                    .getPruned(network, queryVariablesForPrune, evidence) : network;
        }*/

        // Not pruned in resolution
        // removePotentialsWithPrunedVariables(prunedProbNet);

        /*if (purpose == InferencePurpose.POSTERIOR_PROB) {
            removeUniformPotentials(prunedProbNet);
        }*/
        // TODO: check if this point can be moved to the pre-processing method (prunedNetwork?)
        try {
            projectedTablePotentials = prunedProbNet.tableProjectPotentials(evidence);
        } catch (NonProjectablePotentialException | WrongCriterionException e1) {
            throw new IncompatibleEvidenceException("Unexpected inference exception :"
                    + e1.getMessage());
        }

        markovNetworkInference = prunedProbNet.getMarkovDecisionNetwork(projectedTablePotentials);
//        		createMarkovDecisionNetwork(prunedProbNet,projectedTablePotentials); //,purpose

        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = prunedProbNet.getChanceAndDecisionVariables();
        List<List<Variable>> variablesToEliminateLofL = BasicOperations.calculatePartialOrder(probNet);


/*        if (purpose == InferencePurpose.EXPECTED_UTIL) {
            Variable decisionVariable = queryVariables.get(0);
            variablesToEliminate.removeAll(informationalPredecessors);
            variablesToEliminate.remove(decisionVariable);
        } else {*/

        //In resolution the queryVariables are an empty list
        //variablesToEliminate.removeAll(queryVariables);

        //}

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(markovNetworkInference, queryVariables,
                evidence.getVariables(), conditioningVariables,variablesToEliminate);
        VariableEliminationCore variableEliminationScheme = null;
        try {
        variableEliminationScheme =
                new VariableEliminationCore(markovNetworkInference,heuristic,variablesToEliminateLofL);
            } catch (NotEvaluableNetworkException e) {
              e.printStackTrace();
        }

        /*List<Variable> orderOfDecisions = (isPurposeStrategyAndMEU) ? markovNetworkInference
                .getPartialOrder().getAnAdmissibleOrderOfDecisions() : new ArrayList<Variable>(); */
        //List<Variable> orderOfDecisions = markovNetworkInference.getPartialOrder().getAnAdmissibleOrderOfDecisions();
        List<Variable> orderOfDecisions = BasicOperations.getAnAdmissibleOrderOfDecisions(prunedProbNet);

        if (variableEliminationScheme != null) {
/*            variableEliminationScheme.performVariableElimination(queryVariables,
                            evidence,
                            conditioningVariables,
                            markovNetworkInference, true, orderOfDecisions);*/
            /*posteriorUtility =
                    variableEliminationScheme.performVariableEliminationScheme(queryVariables,
                            evidence,
                            conditioningVariables,
                            markovNetworkInference, true, orderOfDecisions);*/
            strategy.putAll(variableEliminationScheme.getStrategy());
        }

/*        posteriorProbOrUtil = calculatePosteriorProbOrUtil(purpose, markovNetworkInference, posteriorUtility,
                queryVariables,orderOfDecisions,conditioningVariables);*/
        posteriorProbOrUtil = calculatePosteriorProbOrUtil(purpose, markovNetworkInference,
                queryVariables,orderOfDecisions,conditioningVariables);

        //if (isPurposeStrategyAndMEU) {
        completeStrategyWithUniformPoliciesIfNecessary();
        //}
        return posteriorProbOrUtil;
    }

    /**
     * @param prunedProbNet A probabilistic network
     * @param projectedTablePotentials The potentials of the network already projected into table
     * @return The markov decision network
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
//    protected ProbNet createMarkovDecisionNetwork(
//            ProbNet prunedProbNet,
//            List<TablePotential> projectedTablePotentials) throws UnexpectedInferenceException, IncompatibleEvidenceException {
//        /*protected MarkovDecisionNetwork createMarkovDecisionNetwork(
//            ProbNet prunedProbNet,
//            List<TablePotential> projectedTablePotentials,
//            InferencePurpose purpose) throws UnexpectedInferenceException, IncompatibleEvidenceException {*/
//        // Remove constant potentials
//        Set<TablePotential> constantPotentials = removeConstantPotentials(projectedTablePotentials); //, purpose
//
//        // Build equivalent Markov network with the TablePotentials obtained when projecting
//        // the potentials of the ProbNet according to the evidence
//        ProbNet markovNetworkInference = prunedProbNet.getMarkovDecisionNetwork(projectedTablePotentials);
//
//        markovNetworkInference.setConstantPotentials(constantPotentials);
//        return markovNetworkInference;
//    }


    protected TablePotential calculatePosteriorProbOrUtil(InferencePurpose purpose,
                                                          ProbNet markovNetworkInference,
                                                          List<Variable> queryVariables, List<Variable> orderOfDecisions, List<Variable> conditioningVariables)
            throws IncompatibleEvidenceException {
        TablePotential posteriorProbOrUtil = null;

/*        if (inferenceState == InferenceState.POSTRESOLUTION && purpose == InferencePurpose.POSTERIOR_PROB) {
            List<? extends Potential> remainingPotentials = markovNetworkInference.getPotentials();
            TablePotential multipliedPotential = (TablePotential) DiscretePotentialOperations
                    .multiplyAndEliminate((List<TablePotential>) remainingPotentials,
                            new ArrayList<Variable>());
            PotentialRole role = (conditioningVariables.isEmpty())? PotentialRole.JOINT_PROBABILITY : PotentialRole.CONDITIONAL_PROBABILITY;
            multipliedPotential.setPotentialRole(role);
            // If resulting potential is a conditional probability, make sure query variables are first in the potential
            if(role == PotentialRole.CONDITIONAL_PROBABILITY && multipliedPotential.getNumVariables()>1)
            {
                List<Variable> variableOrder = new ArrayList<>(queryVariables);
                for(Variable potentialVariable : multipliedPotential.getVariables())
                {
                    if(!variableOrder.contains(potentialVariable))
                        variableOrder.add(potentialVariable);
                }
                multipliedPotential = DiscretePotentialOperations.reorder(multipliedPotential, variableOrder);
            }
            try {
                posteriorProbOrUtil = DiscretePotentialOperations.normalize(multipliedPotential);
            } catch (NormalizeNullVectorException e) {
                throw new IncompatibleEvidenceException("Incompatible Evidence");
            }
        }*/

/*        switch (purpose) {
            case POSTERIOR_UTIL:
            case STRATEGY_AND_MEU:
            case EXPECTED_UTIL:*/
        List<TablePotential> utilityPotentials = new ArrayList<>();
        for (Potential pot : markovNetworkInference.getPotentialsByRole(PotentialRole.UTILITY)) {
            utilityPotentials.add((TablePotential) pot);
        }

        // @26/05/2015
        // Removed as now the scheme has no information neither about the state nor about the purpose
			/*if (posteriorUtility != null) {
				utilityPotentials.add(posteriorUtility);
			}*/

        if (purpose == InferencePurpose.STRATEGY_AND_MEU) {
            utilityPotentials = orderPotentialsByPartialOrder(utilityPotentials, orderOfDecisions);
        }
        posteriorProbOrUtil = DiscretePotentialOperations.sum(utilityPotentials);
        if (purpose == InferencePurpose.EXPECTED_UTIL) {
            posteriorProbOrUtil = putDecisionVariableFirst(posteriorProbOrUtil, queryVariables.get(0));
        }
/*                break;
            default:
                break;
        }*/
        return posteriorProbOrUtil;
    }

    /**
     * @param potential a TablePotential
     * @param decision variable
     * @return A new potential equivalent to the input potential, where the
     *         'decision' appears in the first position
     */
    private TablePotential putDecisionVariableFirst(TablePotential potential,
                                                    Variable decision) {
        TablePotential newPotential = potential;

        List<Variable> variables = potential.getVariables();
        if (variables.indexOf(decision) != 0) {
            List<Variable> reorderedVariables = new ArrayList<>(variables);
            Collections.swap(reorderedVariables, 0, variables.indexOf(decision));
            newPotential = DiscretePotentialOperations.reorder(potential, reorderedVariables);
        }
        return newPotential;
    }

    /**
     * @param variableToDelete Variable
     * @param queryVariables List of variables
     * @param purpose InferencePurpose
     */
    @SuppressWarnings("unused")
    private boolean stopVariableElimination(Variable variableToDelete,
                                            List<Variable> queryVariables, InferencePurpose purpose) {
        return (variableToDelete == null);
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
     * @param set <code>Set<TablePotential></code>
     * @return The list of utility potentials from a list of potentials
     */
    //TODO: maintain?
    @SuppressWarnings("unused")
    protected List<TablePotential> getUtilityPotentials(Set<TablePotential> set) {
        List<TablePotential> utilityPotentials = new ArrayList<>();
        for (TablePotential potential : set) {
            if (potential.isUtility()) {
                utilityPotentials.add(potential);
            }
        }
        return utilityPotentials;
    }

//    /**
//     * resolves the network if it has some decision whose policy has to be
//     * calculated.
//     *
//     * @throws IncompatibleEvidenceException
//     * @throws UnexpectedInferenceException
//     *
//     */
//    private void resolveNetworkIfThereAreDecisionsWithoutPolicy() throws WrongCriterionException,
//            IncompatibleEvidenceException, UnexpectedInferenceException {
//
//        boolean thereAreDecWithoutPolicy = false;
//        List<Variable> decisions = probNet.getVariables(NodeType.DECISION);
//
//        for (int i = 0; (i < decisions.size()) && !thereAreDecWithoutPolicy; i++) {
//            thereAreDecWithoutPolicy = !hasImposedPolicy(decisions.get(i));
//        }
//
//        if (thereAreDecWithoutPolicy) {
//            resolveNetwork();
//        }
//    }

//    private EvidenceCase joinPreAndPostResolutionEvidence() throws IncompatibleEvidenceException {
//        EvidenceCase evidence = new EvidenceCase(getPreResolutionEvidence());
//        try {
//            evidence.addFindings(getPostResolutionEvidence().getFindings());
//        } catch (InvalidStateException e) {
//            e.printStackTrace();
//        }
//        return evidence;
//    }

//    /**
//     * @param variable <code>Variable</code>
//     * @param evidence <code>EvidenceCase</code>
//     * @return A <code>TablePotential</code> with 1.0 in the evidence state and 0.0 in the
//     *         rest.
//     */
//    private TablePotential constructEvidenceTablePotential(Variable variable, EvidenceCase evidence) {
//        TablePotential individualProbability = new TablePotential(Collections.singletonList(variable),
//                PotentialRole.CONDITIONAL_PROBABILITY);
//        int numStates = variable.getNumStates();
//        for (int i = 0; i < numStates; i++) {
//            individualProbability.values[i] = (i != evidence.getState(variable)) ? 0.0 : 1.0;
//        }
//        return individualProbability;
//    }

    /**
     * Removes constant potentials (only have one value in attribute values)
     *
     * @param projectedTablePotentials <code>Collection<TablePotential></code>
     * @return A list of constant potentials removed from
     *         projectedTablePotentials
     * @throws IncompatibleEvidenceException
     */
    // , InferencePurpose purpose (was never used)
    protected Set<TablePotential> removeConstantPotentials(
            Collection<TablePotential> projectedTablePotentials)
            throws IncompatibleEvidenceException {
        boolean addToConstantPotentials;
        boolean includeInMDN;
        Set<TablePotential> constantPotentials = new HashSet<>();
        List<TablePotential> toRemove = new ArrayList<>();
        for (TablePotential potential : projectedTablePotentials) {
            addToConstantPotentials = checkIfAddToConstantPotentials(potential);
            includeInMDN = checkIfIncludeInMarkovDecisionNetwork(potential);
            if (addToConstantPotentials) {
                constantPotentials.add(potential);
            }
            if (!includeInMDN) {
                toRemove.add(potential);
            }
        }
        for (TablePotential potential : toRemove) {
            projectedTablePotentials.remove(potential);
        }
        return constantPotentials;
    }

    /**
     * @param potential <code>TablePotential</code>
     * @return True if and only if the potential has to be added to the list of
     *         constant potentials. It also detects 0 in probability potentials
     *         and then throws IncompatibleEvidenceException
     * @throws IncompatibleEvidenceException
     */
    public static boolean checkIfAddToConstantPotentials(TablePotential potential)
            throws IncompatibleEvidenceException {

        if (potential != null && potential.getPotentialRole() != PotentialRole.UTILITY
                && potential.getVariables().size() == 0 && potential.values[0] == 0.0) {
            throw new IncompatibleEvidenceException("Incompatible Evidence");
        }
        return potential != null && potential.getVariables().size() == 0;
    }

    /**
     * @param potential <code>TablePotential</code>
     * @return True if and only if the potential has to be added to the list of
     *         constant potentials. It also detects 0 in probability potentials
     *         and then throws IncompatibleEvidenceException
     */
    public static boolean checkIfIncludeInMarkovDecisionNetwork(TablePotential potential) {
        return ((potential != null) && (potential.getVariables().size() > 0));
    }

    public static void checkEvaluability(ProbNet probNet) throws NotEvaluableNetworkException {
        boolean isApplicable;

        List<NetworkType> networkTypes = initializeNetworkTypesApplicable();

        isApplicable = false;
        NetworkType networkType = probNet.getNetworkType();
        // Check that there is a network type applicable equal to type of
        // probNet
        for (int i = 0; (i < networkTypes.size()) && !isApplicable; i++) {
            isApplicable = networkType == networkTypes.get(i);
        }

        if (!isApplicable) {
            throw new NotEvaluableNetworkException("Network type " + networkType.toString()
                    + "is not evaluable.");
        } else {
            // Check that the probNet satisfies the specific constraints of the
            // algorithm
            List<PNConstraint> additionalConstraints = initializeAdditionalConstraints();
            // Removed from the for en clause "&& isApplicable"
            //for (int i = 0; (i < additionalConstraints.size()) && isApplicable; i++) {
            // And then replacer to for..each
            /*
                        for (int i = 0; i < additionalConstraints.size(); i++) {
                PNConstraint pnConstraint = additionalConstraints.get(i);
                if (!pnConstraint.checkProbNet(probNet)) {
                    throw new NotEvaluableNetworkException("Constraint " + pnConstraint.toString()
                            + " is not satisfied by the network.");
                }
            }
             */
            for (PNConstraint pnConstraint : additionalConstraints) {
                if (!pnConstraint.checkProbNet(probNet)) {
                    throw new NotEvaluableNetworkException("Constraint " + pnConstraint.toString()
                            + " is not satisfied by the network.");
                }
            }
        }
    }

    @Override
    public Potential getExpectedUtilities(Variable decisionVariable)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        ProbNet reducedProbNet;
        // reducedProbNet = constructAuxiliaryNetwork(probNet);
        reducedProbNet = probNet;
        List<Variable> queryVariables = new ArrayList<>();
        queryVariables.add(decisionVariable);
        TablePotential globalUtility = performInference(reducedProbNet,
                InferencePurpose.EXPECTED_UTIL, queryVariables, new EvidenceCase(
                        getPreResolutionEvidence()));

        return globalUtility;
    }

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException,
            UnexpectedInferenceException {
        Intervention optimalInterv;
        //resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        Intervention[] interventions = globalUtility.interventions;
        optimalInterv = (interventions!=null)?interventions[0]:null;
        return optimalInterv;
    }

    private static boolean withInterventions(TablePotential auxPot) {
        Intervention[] auxInterv = auxPot.interventions;
        return auxInterv != null && auxInterv.length > 0 && auxInterv[0]!=null;
    }

    private static Set<TablePotential> getPotentialsWithDecisionInIntervention(Variable dec,
                                                                               Set<TablePotential> inputPotentials) {
        Set<TablePotential> potsWithDecInIntervention = new HashSet<>();
        for (TablePotential auxPot : inputPotentials) {
            if (hasDecisionInIntervention(dec, auxPot)) {
                potsWithDecInIntervention.add(auxPot);
            }
        }
        return potsWithDecInIntervention;
    }

    private static boolean hasDecisionInIntervention(Variable dec, TablePotential auxPot) {
        return withInterventions(auxPot) && auxPot.interventions[0].hasInterventionForDecision(dec);
    }

    public static List<TablePotential> orderPotentialsByPartialOrder(
            List<TablePotential> utilityPotentialsVariable,List<Variable> decisionsUntilEnd) {
        List<TablePotential> newList = new ArrayList<>();
        Set<TablePotential> inputPotentials = new HashSet<>();

        for (Potential auxPot:utilityPotentialsVariable){
            inputPotentials.add((TablePotential) auxPot);
        }

        Set<TablePotential> withoutInterv = new HashSet<>();
        //Remove from inputPotentials the potentials without Interventions
        for (TablePotential auxPot: inputPotentials){
            if (!withInterventions(auxPot)){
                withoutInterv.add(auxPot);
            }
        }


        for (Variable dec: decisionsUntilEnd){
            Set<TablePotential> potsWithDecInIntervention;
            potsWithDecInIntervention = getPotentialsWithDecisionInIntervention(dec,inputPotentials);
            inputPotentials.removeAll(potsWithDecInIntervention);
            newList.addAll(potsWithDecInIntervention);
        }

        inputPotentials.removeAll(withoutInterv);
        newList.addAll(withoutInterv);

        newList.addAll(inputPotentials);
        return newList;

    }
}