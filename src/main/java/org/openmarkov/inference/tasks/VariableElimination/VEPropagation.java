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
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.Finding;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.PolicyType;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.TemporalNetOperations;
import org.openmarkov.core.model.network.UtilityOperations;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.NoMixedParents;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.constraint.PNConstraint;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Task: propagation
 * This task returns the probability of each chance variable and the utility of each utility node.
 *
 * Input: a symmetric network and a list of variables of interest.
 * Optional input: post-resolution evidence.
 *
 * Output: a table for each utility or chance node
 *
 * @author mluque
 * @author fjdiez
 * @author marias
 * @author jorgepmartin
 * @author artasom
 */

public class VEPropagation extends Resolution {

    private VariableEliminationCore variableEliminationCore = null;

    HashMap<Variable, TablePotential> individualProbabilities = new HashMap<>();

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

    public TablePotential getJointProbability(List<Variable> interestVariables)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getJointProbability(interestVariables);
    }


    @Override
    public HashMap<Variable, TablePotential> getProbsAndUtilities()
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return individualProbabilities;
    }

    //@Override
    public HashMap<Variable, TablePotential> getProbsAndUtilities(List<Variable> variablesOfInterest)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        ProbNet prunedNet;

        if (hasOnlyChanceNodes(probNet)) {
            List<Variable> unobservedVariablesOfInterest = new ArrayList<Variable>(variablesOfInterest);
            unobservedVariablesOfInterest.removeAll(getPostResolutionEvidence().getVariables());
            EvidenceCase evidence = null; //joinPreAndPostResolutionEvidence();
            // Prune the nodes that are barren for all the queries
            prunedNet = ProbNetOperations.getPruned(probNet, unobservedVariablesOfInterest,
                    evidence);
        } else {
            prunedNet = probNet;
        }
        return null; //getProbsAndUtilitiesAfterFirstPrune(prunedNet, variablesOfInterest);
    }

    public VEPropagation(ProbNet network, List<Variable> variablesOfInterest)
            throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        this(network, variablesOfInterest, null, null);
    }

    /**
     * @param network Probabilistic network to be resolved
     * @param preResolutionEvidence Pre-resolution evidence
     * @param postResolutionEvidence Post-resolution evidence
     *
     * @throws NotEvaluableNetworkException
     *             Constructor
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    public VEPropagation(ProbNet network, List<Variable> variablesOfInterest,
                         EvidenceCase preResolutionEvidence,
                         EvidenceCase postResolutionEvidence)
            throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        super(network);

        ProbNet preprocessedNetwork;
        ProbNet markovNetworkInference;
        EvidenceCase evidence = joinResolutionEvidence(preResolutionEvidence, postResolutionEvidence);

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
        //TODO: replicate method calculatePosteriorProbOrUtil (?) or which one

        //1. Check the consistency of the network and of the pre-resolution evidence.
        // TODO: check the consistency of the pre-resolution evidence.
        // TODO: Check the consistency of the network, the evidence, and the policies.
        if (!isEvaluable(probNet)) {
            throw new NotEvaluableNetworkException("Not evaluable (VEResolution)");
        }
        //2. If the network has temporal nodes, expand the network to the specified horizon.
        if (isTemporal) {
            this.probNet = TemporalNetOperations.expandNetwork(probNet);
            this.pNESupport = this.probNet.getPNESupport();
        }

        // 3. Extend the pre-resolution evidence.
        try {
            if (preResolutionEvidence != null) {
                preResolutionEvidence.extendEvidence(probNet);
            }
        } catch (IncompatibleEvidenceException | InvalidStateException | WrongCriterionException e) {
            e.printStackTrace();
        }

        // 4. If the network has temporal nodes, apply discounts.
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
        probNet = ProbNetOperations.convertNumericalVariablesToFS(probNet, preResolutionEvidence);

        // 7. If the network is not resolved, resolve it and add the policies to this network
        boolean hasDecisions = false;
        boolean wholePoliciesSet = true;

        List<Node> decisionNodes = probNet.getNodes(NodeType.DECISION);

        if (decisionNodes != null) {
            int numberDecisionNodes = decisionNodes.size();
            int i = 0;
            hasDecisions = numberDecisionNodes > 0;
            if (hasDecisions) {
                while (wholePoliciesSet & i < numberDecisionNodes) {
                    wholePoliciesSet = decisionNodes.get(i).hasPolicy();
                    i++;
                }
            }
        }

        try {
            if (hasDecisions & !wholePoliciesSet) {
                VEResolution veResolution = new VEResolution(network, preResolutionEvidence);
                for (Node decisionNode : decisionNodes) {
                    decisionNode.setPolicyType(PolicyType.OPTIMAL);
                    decisionNode.setPotential(veResolution.getOptimizedPolicy(probNet.getVariable(decisionNode.getName())));
                }
            }
        } catch (NodeNotFoundException e) {
            e.printStackTrace();
        }

        // 8. Extend the post-resolution evidence
        try {
            if (postResolutionEvidence != null) {
                postResolutionEvidence.extendEvidence(probNet);
            }
        } catch (IncompatibleEvidenceException | InvalidStateException | WrongCriterionException e) {
            e.printStackTrace();
        }

        // TODO Revise: 9. For each super-value node, create a new node whose parents are all chance or decision nodes.
        if (!hasOnlyChanceNodes(network)) {
            probNet = BasicOperations.removeSuperValueNodes(network, null, false, true,
                    null);
            //replaceDecisionsByChanceNodesWithPolicies(probNet, null);
        }

        // 10. Invoke variable elimination for each variable of interest:
        if (variablesOfInterest != null) {
            for (Variable variableOfInterest : variablesOfInterest) {
                //TODO: "deep copy" necessary?
                // (a) Create a copy of the pre-processed network.
                preprocessedNetwork = probNet.copy();
                // (b) Prune all the nodes except the variable of interest and its ancestors (and the corresponding findings).
                List<Variable> variablesNotToBePruned = new ArrayList<>();
                variablesNotToBePruned.add(variableOfInterest);
                ArrayList<Node> nodesAndAncestors = new ArrayList<Node>(1);
                nodesAndAncestors.add(preprocessedNetwork.getNode(variableOfInterest));
                for (Node node : nodesAndAncestors) {
                    variablesNotToBePruned.add(node.getVariable());
                }
                // TODO Revise: findings? post-resol evidence getFindings?
                for (Finding finding : postResolutionEvidence.getFindings()) {
                    if (!variablesNotToBePruned.contains(finding.getVariable())) {
                        variablesNotToBePruned.add(finding.getVariable());
                    }
                }
                preprocessedNetwork = ProbNetOperations.getPruned(preprocessedNetwork, variablesNotToBePruned, evidence);
                // (c) Project the tables and build the Markov decision network.
                markovNetworkInference = ProjectTablesAndBuildMarkovDecisionNetwork(preprocessedNetwork, getPreResolutionEvidence());
                // (e) Variables to eliminate: all in the Markov decision network except the variable of interest.
                InvokeVariableEliminationCore(markovNetworkInference, getPreResolutionEvidence(), variableOfInterest);
            }
        }


        //TODO: should this step be moved to the core?
        completeStrategyWithUniformPoliciesIfNecessary();
    }

    private void InvokeVariableEliminationCore(ProbNet network, EvidenceCase evidence, Variable variableOfInterest) {
        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = probNet.getChanceAndDecisionVariables();
        variablesToEliminate.remove(variableOfInterest);
        List<List<Variable>> variablesToEliminate2 = BasicOperations.calculatePartialOrder(probNet);
        // TODO: this line or the one previous to the previous one must be removed
        variablesToEliminate2.remove(variableOfInterest);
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
        //TODO: what happens if evidence contains variable?
        try {
            individualProbabilities.put(variableOfInterest,
                    variableEliminationCore.getProbsAndUtilities(Collections.singletonList(variableOfInterest)).get(variableOfInterest));
        } catch (IncompatibleEvidenceException | UnexpectedInferenceException e) {
            e.printStackTrace();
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


    private void replaceDecisionsByChanceNodesWithPoliciesPR(ProbNet probNet) {
        // Change decision nodes by chance nodes whose probability potential
        // is given by the corresponding policy
        List<Node> decisions = probNet.getNodes(NodeType.DECISION);
        for (Node decision : decisions) {
            Variable varDecision = decision.getVariable();

            //if ((informationalPredecessors == null) || (!informationalPredecessors.contains(varDecision))) {

            Potential policy = getImposedPolicy(varDecision);
            if (policy != null) {
                List<Node> childrenOfDecision = probNet.getNode(varDecision).getChildren();
                // Remove decision
                probNet.removeNode(decision);
                // Create a chance node for the same variable
                Node decisionNode = probNet.addNode(varDecision, NodeType.CHANCE);

                // Add the links to the children (chance) of decision node
                for (Node child : childrenOfDecision) {
                    NodeType type = child.getNodeType();
                    if (type == NodeType.CHANCE || type == NodeType.UTILITY) {
                        try {
                            probNet.addLink(varDecision, child.getVariable(), true);
                        } catch (NodeNotFoundException e) {
                            e.printStackTrace();
                        }
                    }
                }

                // Incoming Links for the variable
                List<Variable> domainPolicy = policy.getVariables();
                domainPolicy.remove(varDecision);
                for (Variable varInDomain : domainPolicy) {
                    try {
                        probNet.addLink(varInDomain, varDecision, true);
                    } catch (NodeNotFoundException e) {
                        e.printStackTrace();
                    }
                }

                List<Potential> potentials = decisionNode.getPotentials();
                if (potentials != null) {
                    for (Potential potential : potentials) {
                        decisionNode.removePotential(potential);
                    }
                }

                // Potential probability for the variable
                probNet.addPotential(policy);
            }
            //}
        }
    }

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
                this.probNet, queryVariables, evidenceVariables, conditioningVariables,variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);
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
        TablePotential globalUtility = null; /*performInference(reducedProbNet,
                InferencePurpose.EXPECTED_UTIL, queryVariables, new EvidenceCase(
                        getPreResolutionEvidence()));*/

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

    private EvidenceCase joinResolutionEvidence(EvidenceCase preResolutionEvidence,
                                                EvidenceCase postResolutionEvidence)
            throws IncompatibleEvidenceException {
        EvidenceCase evidence = new EvidenceCase(preResolutionEvidence);
        try {
            evidence.addFindings(postResolutionEvidence.getFindings());
        } catch (InvalidStateException e) {
            e.printStackTrace();
        }
        return evidence;
    }
}