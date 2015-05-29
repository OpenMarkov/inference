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
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.InvalidStateException;
import org.openmarkov.core.exception.NodeNotFoundException;
import org.openmarkov.core.exception.NonProjectablePotentialException;
import org.openmarkov.core.exception.NormalizeNullVectorException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.exception.UnexpectedInferenceException;
import org.openmarkov.core.exception.WrongCriterionException;
import org.openmarkov.core.exception.WrongGraphStructureException;
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.InferenceAlgorithm;
import org.openmarkov.core.inference.PartialOrder;
import org.openmarkov.core.inference.annotation.InferenceAnnotation;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.Resolution;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.MarkovDecisionNetwork;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.NoMixedParents;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.constraint.PNConstraint;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.PotentialRole;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.potential.UniformPotential;
import org.openmarkov.core.model.network.potential.operation.DiscretePotentialOperations;
import org.openmarkov.core.model.network.type.BayesianNetworkType;
import org.openmarkov.core.model.network.type.InfluenceDiagramType;
import org.openmarkov.core.model.network.type.MPADType;
import org.openmarkov.core.model.network.type.NetworkType;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.variableElimination.VariableEliminationScheme;

/**
 * Variable elimination algorithm for Bayesian networks and influence diagrams.
 * Propagation in influence diagrams allows two types of evidences:
 * pre-resolution (Ezawa's), and post-resolution (Luque and Diez').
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
    private List<NetworkType> networkTypesApplicable;

    /**
     * Set of additional constraints that the ProbNet must satisfy in
     * conjunction with the constraints typical of the network types. Its
     * initial value must be null, instead of an empty ArrayList<PNCconstraint>,
     * so that the method getRequiredConstraints of its child classes detect
     * when this property has not been initialized
     */
    private List<PNConstraint> additionalConstraints;

    /**
     * It indicates if it is allowed to use coalescence in the Interventions obtained from the evaluation
     */
    protected boolean useCoalescedInterventions;

    /**
     * @return A new <code>ArrayList</code> of <code>PNConstraint</code>.
     */
    protected static List<PNConstraint> initializeAdditionalConstraints() {
        List<PNConstraint> constraints = new ArrayList<PNConstraint>();
        constraints.add(new NoMixedParents());
        return constraints;
    }

    /**
     * @return An <code>ArrayList</code> of <code>NetworkType</code> where the
     *         algorithm can be applied: Bayesian networks and influence
     *         diagrams.
     */
    protected static List<NetworkType> initializeNetworkTypesApplicable() {
        List<NetworkType> networkTypes = new ArrayList<NetworkType>();
        networkTypes.add(BayesianNetworkType.getUniqueInstance());
        networkTypes.add(InfluenceDiagramType.getUniqueInstance());
        networkTypes.add(MPADType.getUniqueInstance());
        return networkTypes;
    }

    /**
     * @return An <code>ArrayList</code> of <code>NetworkType</code> where the
     *         algorithm can be applied: Bayesian networks and influence
     *         diagrams.
     */
    protected final List<NetworkType> getNetworkTypesApplicable() {

        if (networkTypesApplicable == null) {
            networkTypesApplicable = initializeNetworkTypesApplicable();
        }
        return networkTypesApplicable;
    }

    /**
     * @return The additional constraints. If it is null then it is initialized.
     */
    protected final Collection<PNConstraint> getAdditionalConstraints() {

        if (additionalConstraints == null) {
            additionalConstraints = initializeAdditionalConstraints();
        }
        return additionalConstraints;
    }

    //TODO: no override now
    //@Override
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

    /**
     * @param probNet
     * @throws NotEvaluableNetworkException
     *             Constructor
     */
    public VEResolution(ProbNet probNet) throws NotEvaluableNetworkException {
        super(probNet);
        this.probNet = probNet.copy();
        this.pNESupport = this.probNet.getPNESupport();
        setInferenceStateAndInitializeStructures(InferenceState.PRERESOLUTION);
        setConditioningVariables(new ArrayList<Variable>());
        useCoalescedInterventions = true;
        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });
    }

    /**
     * @param state
     *            Sets the inference state and initialize the structures if the
     *            state is 'PRERESOLUTION'
     */
    private void setInferenceStateAndInitializeStructures(InferenceState state) {

        inferenceState = state;
        switch (state) {
            case PRERESOLUTION:
                strategy = new HashMap<>();
                globalUtility = null;
                break;
            default:
                break;
        }
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        return strategy.get(decisionVariable);
    }

    /**
     * @param network
     * @param utilityVariables
     * @return An auxiliary Cooper policy network for computing the posterior
     *         probabilities and utilities. If purpose!=POSTERIOR_UTIL and
     *         'utilityVariables' contains a variable then its utility function
     *         is kept in the diagram. If purpose!=POSTERIOR_UTIL and
     *         'utilityVariables'==null then utility potentials are removed. If
     *         purpose==POSTERIOR_UTIL then a sum of ordinary utility nodes are
     *         kept.
     *
     */
    protected ProbNet constructCooperPolicyNetwork(ProbNet network, InferencePurpose purpose,
                                                   List<Variable> informationalPredecessors, List<Variable> utilityVariables) {
        ProbNet cooperNet = null;
        boolean includeUtilities;
        Variable utilityVariable = null;

        if (hasOnlyChanceNodes(network)) {
            // In Bayesian networks we do nothing: use the original network
            cooperNet = network;
        } else {
            if ((inferenceState == InferenceState.PRERESOLUTION)
                    || (purpose == InferencePurpose.EXPECTED_UTIL)) {
                includeUtilities = true;
            } else {// POSTRESOLUTION
                includeUtilities = utilityVariables != null && !utilityVariables.isEmpty();
                if (includeUtilities && utilityVariables.size() == 1) {
                    utilityVariable = utilityVariables.get(0);
                }
            }
            if (includeUtilities) {
                cooperNet = BasicOperations.removeSuperValueNodes(network, null, false, true,
                        utilityVariable);
            } else {
                cooperNet = BasicOperations.removeUtilityNodes(network);
            }
            replaceDecisionsByChanceNodesWithPolicies(cooperNet, informationalPredecessors);
        }
        return cooperNet;
    }

    /**
     * @param probNet
     *            Replaces decision nodes in 'probNet' by chance nodes by using
     *            the corresponding policies. In PRERESOLUTION phase only
     *            imposed policies are used. In POSTRESOLUTION phase both
     *            imposed and calculated policies are used. Decision nodes in
     *            'informationalPredecessors' are not changed.
     * @param informationalPredecessors
     */
    private void replaceDecisionsByChanceNodesWithPolicies(ProbNet probNet, List<Variable> informationalPredecessors) {
        // Change decision nodes by chance nodes whose probability potential
        // is given by the corresponding policy
        List<Node> decisions = probNet.getNodes(NodeType.DECISION);
        for (Node decision : decisions) {
            Variable varDecision = decision.getVariable();

            if ((informationalPredecessors == null) || (!informationalPredecessors.contains(varDecision))) {

                Potential policy = (inferenceState == InferenceState.PRERESOLUTION) ? getImposedPolicy(varDecision)
                        : getCurrentPolicy(varDecision);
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
            }
        }
    }

    /**
     * @param decision
     * @return the policy existing for the decision. It can be (1) an imposed
     *         policy, or (2) a policy calculated when the network was
     *         evaluated.
     */
    private Potential getCurrentPolicy(Variable decision) {
        Potential policy = getImposedPolicy(decision);
        if (policy == null) {
            policy = strategy.get(decision);
        }
        return policy;
    }

    /**
     * @param network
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
     * @param conditioningVariables
     * @param variablesToEliminate
     * @return <code>EliminationHeuristic</code>
     */
    protected EliminationHeuristic heuristicFactory(MarkovDecisionNetwork markovNetworkInference,
                                                    List<Variable> queryVariables, List<Variable> evidenceVariables,
                                                    List<Variable> conditioningVariables, List<Variable> variablesToEliminate) {
        PartialOrder partialOrder = markovNetworkInference.getPartialOrder();
        List<List<Variable>> projectedOrderVariables = partialOrder.projectPartialOrder(
                queryVariables, evidenceVariables, conditioningVariables,variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);
    }

    /**
     * @throws IncompatibleEvidenceException
     *             Resolves the network: Computes the optimized policies and the
     *             global utility. The new state is POSTRESOLUTION.
     * @throws UnexpectedInferenceException
     */
    private void resolveNetwork() throws WrongCriterionException, IncompatibleEvidenceException,
            UnexpectedInferenceException {

        resolveNetwork(InferencePurpose.STRATEGY_AND_MEU);
    }

    /**
     * @throws IncompatibleEvidenceException
     *             Resolves the network: Computes the optimized policies and the
     *             global utility. The new state is POSTRESOLUTION.
     * @throws UnexpectedInferenceException
     */
    private void resolveNetwork(InferencePurpose purpose) throws WrongCriterionException,
            IncompatibleEvidenceException, UnexpectedInferenceException {

        ProbNet reducedProbNet = null;
        reducedProbNet = constructCooperPolicyNetwork(probNet, null, null, null);
        TablePotential globalUtility = performInference(reducedProbNet, purpose,
                new ArrayList<Variable>(), new EvidenceCase(getPreResolutionEvidence()));
        if (purpose == InferencePurpose.STRATEGY_AND_MEU) {
            this.globalUtility = globalUtility;
        }

        inferenceState = InferenceState.POSTRESOLUTION;
    }

    /**
     * This method has been designed to be used in both states: PRERESOLUTION
     * and POSTRESOLUTION. It implements the basic variable elimination scheme.
     * In PRESOLUTION state it computes the optimized policies and the global
     * utility. In POSTRESOLUTION state it calculates the posterior
     * probabilities and utilities.
     *
     * @param network
     * @throws WrongCriterionException
     */
    protected TablePotential performInference(ProbNet network, InferencePurpose purpose,
                                              List<Variable> queryVariables, EvidenceCase evidence)
            throws UnexpectedInferenceException, IncompatibleEvidenceException {

        MarkovDecisionNetwork markovNetworkInference = null;
        ProbNet prunedProbNet = null;
        List<TablePotential> projectedTablePotentials;
        TablePotential posteriorProbOrUtil = null;
        TablePotential posteriorUtility = null;
        List<Variable> informationalPredecessors = null;

        boolean isPurposeStrategyAndMEU = purpose == InferencePurpose.STRATEGY_AND_MEU;
        if (purpose == InferencePurpose.EXPECTED_UTIL) {
            informationalPredecessors =
                    ProbNetOperations.getInformationalPredecessors(network, queryVariables.get(0));
        }else if (isPurposeStrategyAndMEU) {
            strategy = new HashMap<>();
        }

        if (inferenceState == InferenceState.PRERESOLUTION) {
            prunedProbNet = network;
        } else {// POSTRESOLUTION:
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
        }

        removePotentialsWithPrunedVariables(prunedProbNet);

        if (purpose == InferencePurpose.POSTERIOR_PROB) {
            removeUniformPotentials(prunedProbNet);
        }
        try {
            projectedTablePotentials = prunedProbNet.tableProjectPotentials(evidence);
        } catch (NonProjectablePotentialException | WrongCriterionException e1) {
            throw new IncompatibleEvidenceException("Unexpected inference exception :"
                    + e1.getMessage());
        }

        markovNetworkInference = createMarkovDecisionNetwork(prunedProbNet,projectedTablePotentials,purpose);

        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = prunedProbNet.getChanceAndDecisionVariables();
        if (purpose == InferencePurpose.EXPECTED_UTIL) {
            Variable decisionVariable = queryVariables.get(0);
            variablesToEliminate.removeAll(informationalPredecessors);
            variablesToEliminate.remove(decisionVariable);
        } else {
            variablesToEliminate.removeAll(queryVariables);
        }

        EliminationHeuristic heuristic;

        // Create heuristic instance
        heuristic = heuristicFactory(markovNetworkInference, queryVariables,
                evidence.getVariables(), conditioningVariables,variablesToEliminate);
        VariableEliminationScheme variableEliminationScheme = null;
        try {
            variableEliminationScheme =
                    new VariableEliminationScheme(markovNetworkInference,heuristic,evidence,variablesToEliminate);
        } catch (NotEvaluableNetworkException e) {
            e.printStackTrace();
        }

        List<Variable> orderOfDecisions = (isPurposeStrategyAndMEU) ? markovNetworkInference
                .getPartialOrder().getAnAdmissibleOrderOfDecisions() : new ArrayList<Variable>();

        //TODO: Added here on 27/05/2014. This should was part of the scheme
        recordStatistics();

        if (variableEliminationScheme != null) {
            posteriorUtility =
                    variableEliminationScheme.performVariableEliminationScheme(queryVariables,
                            evidence,
                            conditioningVariables,
                            markovNetworkInference, true, orderOfDecisions);
            strategy.putAll(variableEliminationScheme.getStrategy());
        }

        //TODO: Added here on 27/05/2014. This should was part of the scheme
        recordStatistics();

        posteriorProbOrUtil = calculatePosteriorProbOrUtil(purpose, markovNetworkInference, posteriorUtility,
                queryVariables,orderOfDecisions,conditioningVariables);

        if (isPurposeStrategyAndMEU) {
            completeStrategyWithUniformPoliciesIfNecessary();
        }
        return posteriorProbOrUtil;
    }

    /**
     * @param prunedProbNet
     * @param projectedTablePotentials
     * @param purpose
     * @return
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    protected MarkovDecisionNetwork createMarkovDecisionNetwork(
            ProbNet prunedProbNet,
            List<TablePotential> projectedTablePotentials,
            InferencePurpose purpose) throws UnexpectedInferenceException, IncompatibleEvidenceException {
        // Remove constant potentials
        Set<TablePotential> constantPotentials = removeConstantPotentials(projectedTablePotentials, purpose);

        MarkovDecisionNetwork markovNetworkInference;
        // Build equivalent Markov network with the TablePotentials obtained when projecting
        // the potentials of the ProbNet according to the evidence
        try {
            markovNetworkInference = new MarkovDecisionNetwork(prunedProbNet, projectedTablePotentials);
        } catch (WrongGraphStructureException e) {
            throw new UnexpectedInferenceException(e.getMessage());
        }

        markovNetworkInference.setConstantPotentials(constantPotentials);
        return markovNetworkInference;
    }

    protected TablePotential calculatePosteriorProbOrUtil(InferencePurpose purpose,
                                                          MarkovDecisionNetwork markovNetworkInference, TablePotential posteriorUtility,
                                                          List<Variable> queryVariables, List<Variable> orderOfDecisions, List<Variable> conditioningVariables)
            throws IncompatibleEvidenceException {
        TablePotential posteriorProbOrUtil = null;

        if (inferenceState == InferenceState.POSTRESOLUTION && purpose == InferencePurpose.POSTERIOR_PROB) {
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
        }

        switch (purpose) {
            case POSTERIOR_UTIL:
            case STRATEGY_AND_MEU:
            case EXPECTED_UTIL:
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
                break;
            default:
                break;
        }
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
     */
    private void completeStrategyWithUniformPoliciesIfNecessary() {

        List<Variable> decisionVariables = probNet.getVariables(NodeType.DECISION);
        List<Variable> conditioningVariables = this.getConditioningVariables();
        for (Variable decisionVariable : decisionVariables) {
            if ((getCurrentPolicy(decisionVariable) == null)
                    && (!conditioningVariables.contains(decisionVariable))) {
                List<Variable> variables = new ArrayList<Variable>();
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
     * @param prunedProbNet
     *            Eliminates Uniform potentials, because they are unnecessary
     *            for the inference
     */
    private void removeUniformPotentials(ProbNet prunedProbNet) {
        for (Node node : prunedProbNet.getNodes()) {
            for (Potential potential : node.getPotentials()) {
                if (potential instanceof UniformPotential
                        && potential.getPotentialRole() != PotentialRole.UTILITY) {
                    node.removePotential(potential);
                }
            }
        }
    }

    /**
     * @param set
     * @return The list of utility potentials from a list of potentials
     */
    //TODO: maintain?
    @SuppressWarnings("unused")
    protected List<TablePotential> getUtilityPotentials(Set<TablePotential> set) {
        List<TablePotential> utilityPotentials = new ArrayList<TablePotential>();
        for (TablePotential potential : set) {
            if (potential.isUtility()) {
                utilityPotentials.add(potential);
            }
        }
        return utilityPotentials;
    }

    /**
     * Removes those potentials that contain a variable that does not appear in
     * the network after being pruned.
     *
     * @param prunedProbNet
     */
    private void removePotentialsWithPrunedVariables(ProbNet prunedProbNet) {

        List<Potential> potentials = prunedProbNet.getPotentials();

        for (Potential potential : potentials) {
            List<Variable> potentialVariables = potential.getVariables();
            boolean removePotential = false;
            for (int j = 0; j < potentialVariables.size() && !removePotential; j++) {
                removePotential = !prunedProbNet.containsVariable(potentialVariables.get(j));
            }
            if (removePotential) {
                prunedProbNet.removePotential(potential);
            }
        }
    }

    @Override
    public TablePotential getGlobalUtility() throws IncompatibleEvidenceException,
            UnexpectedInferenceException {

        resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        return globalUtility;
    }

    /**
     * Resolves the network if the inference algorithm is in the PRERESOLUTION
     * state
     *
     * @throws IncompatibleEvidenceException
     * @throws UnexpectedInferenceException
     */
    private void resolveNetworkIfPreResolutionState(InferencePurpose purpose)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        if (inferenceState == InferenceState.PRERESOLUTION) {
            try {
                resolveNetwork(purpose);
            } catch (WrongCriterionException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public HashMap<Variable, TablePotential> getProbsAndUtilities()
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        return getProbsAndUtilitiesAfterFirstPrune(probNet, probNet.getVariables());
    }

    @Override
    public HashMap<Variable, TablePotential> getProbsAndUtilities(List<Variable> variablesOfInterest)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        ProbNet prunedNet;

        if (hasOnlyChanceNodes(probNet)) {
            List<Variable> unobservedVariablesOfInterest = new ArrayList<Variable>(variablesOfInterest);
            unobservedVariablesOfInterest.removeAll(getPostResolutionEvidence().getVariables());
            EvidenceCase evidence = joinPreAndPostResolutionEvidence();
            // Prune the nodes that are barren for all the queries
            prunedNet = ProbNetOperations.getPruned(probNet, unobservedVariablesOfInterest,
                    evidence);
        } else {
            prunedNet = probNet;
        }
        return getProbsAndUtilitiesAfterFirstPrune(prunedNet, variablesOfInterest);
    }

    /**
     * resolves the network if it has some decision whose policy has to be
     * calculated.
     *
     * @throws IncompatibleEvidenceException
     * @throws UnexpectedInferenceException
     *
     */
    private void resolveNetworkIfThereAreDecisionsWithoutPolicy() throws WrongCriterionException,
            IncompatibleEvidenceException, UnexpectedInferenceException {

        boolean thereAreDecWithoutPolicy = false;
        List<Variable> decisions = probNet.getVariables(NodeType.DECISION);

        for (int i = 0; (i < decisions.size()) && !thereAreDecWithoutPolicy; i++) {
            thereAreDecWithoutPolicy = !hasImposedPolicy(decisions.get(i));
        }

        if (thereAreDecWithoutPolicy) {
            resolveNetwork();
        }
    }

    @Override
    public TablePotential getJointProbability(List<Variable> interestVariables)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        EvidenceCase evidence = joinPreAndPostResolutionEvidence();

        // Calculate intersections of interest and evidence variable sets
        List<Variable> interestVariablesWithEvidence = new ArrayList<Variable>(interestVariables);
        interestVariablesWithEvidence.retainAll(evidence.getVariables());
        List<Variable> evidencelessInterestVariables = new ArrayList<>(interestVariables);
        evidencelessInterestVariables.removeAll(evidence.getVariables());

        TablePotential jointProbability = getJointProbabilityOrUtility(probNet,
                InferencePurpose.POSTERIOR_PROB, evidencelessInterestVariables, evidence);
        List<TablePotential> potentialsToMultiply = new ArrayList<>();
        potentialsToMultiply.add(jointProbability);
        for (Variable intersectionVariable : interestVariablesWithEvidence) {
            potentialsToMultiply
                    .add(constructEvidenceTablePotential(intersectionVariable, evidence));
        }
        return DiscretePotentialOperations.multiply(potentialsToMultiply);
    }

    /**
     * @param net
     * @param interestVariables
     * @return The individual probabilities for each interest variable. It
     *         assumes that the network has been pruned if the interest
     *         variables are not all the variables in the network
     * @throws IncompatibleEvidenceException
     * @throws UnexpectedInferenceException
     */
    private HashMap<Variable, TablePotential> getProbsAndUtilitiesAfterFirstPrune(ProbNet net,
                                                                                  List<Variable> interestVariables) throws IncompatibleEvidenceException,
            UnexpectedInferenceException {

        EvidenceCase evidence = joinPreAndPostResolutionEvidence();

        checkIfEvidenceIsCompatible(net, evidence);

        HashMap<Variable, TablePotential> individualProbabilities = new HashMap<>();

        for (Variable variable : interestVariables) {
            individualProbabilities.put(variable,
                    getIndividualProbabilityOrUtility(net, variable, evidence));
        }
        return individualProbabilities;
    }

    private EvidenceCase joinPreAndPostResolutionEvidence() throws IncompatibleEvidenceException {
        EvidenceCase evidence = new EvidenceCase(getPreResolutionEvidence());
        try {
            evidence.addFindings(getPostResolutionEvidence().getFindings());
        } catch (InvalidStateException e) {
            e.printStackTrace();
        }
        return evidence;
    }

    /**
     * Checks if the evidence is compatible with the network (structure and
     * potentials)
     *
     * @param net
     * @param evidence
     * @throws IncompatibleEvidenceException
     * @throws UnexpectedInferenceException
     */
    private void checkIfEvidenceIsCompatible(ProbNet net, EvidenceCase evidence)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        if (evidence.getFindings().size() < net.getChanceAndDecisionVariables().size()) {
            TablePotential jointProbability = getJointProbabilityOrUtility(net,
                    InferencePurpose.POSTERIOR_PROB, evidence.getVariables(), new EvidenceCase());
            if (jointProbability.getValue(evidence) <= 0.0) {
                throw new IncompatibleEvidenceException(
                        "The probability of the introduced evidence is 0.0");
            }
        }
    }

    /**
     * It is invoked from getIndividualProbabilities when a prune, common to all
     * the variables of interest, has been perform. This method performs, for
     * each variable of interest, a second pruning. The probabilities of the
     * variables with evidence are also returned by the method. These
     * probabilities can be set from the beginning with value 1.0 for the state
     * of the evidence and 0.0 for the other states
     *
     * @param evidence EvidenceCase
     * @param variable
     *          <code>Variable</code>.
     * @param evidence
     *            <code>EvidenceCase</code>.
     * @return the probabilities or each variable in a <code>HashMap</code> with
     *         <code>key = String</code> (variable name) and
     *         <code>value = Potential</code> identified by its name.
     * @throws NormalizeNullVectorException
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    protected TablePotential getIndividualProbabilityOrUtility(ProbNet net, Variable variable,
                                                               EvidenceCase evidence) throws UnexpectedInferenceException,
            IncompatibleEvidenceException {

        TablePotential result;
        if (evidence.contains(variable)) {
            result = constructEvidenceTablePotential(variable, evidence);
        } else {
            NodeType nodeType = net.getNode(variable).getNodeType();
            InferencePurpose purpose = (nodeType == NodeType.UTILITY) ? InferencePurpose.POSTERIOR_UTIL
                    : InferencePurpose.POSTERIOR_PROB;
            result = getJointProbabilityOrUtility(net, purpose, Arrays.asList(variable), evidence);
        }
        return result;
    }

    /**
     * @param variable
     * @param evidence
     * @return A <code>TablePotential</code> with 1.0 in the evidence state and 0.0 in the
     *         rest.
     */
    private TablePotential constructEvidenceTablePotential(Variable variable, EvidenceCase evidence) {
        TablePotential individualProbability = new TablePotential(Arrays.asList(variable),
                PotentialRole.CONDITIONAL_PROBABILITY);
        int numStates = variable.getNumStates();
        for (int i = 0; i < numStates; i++) {
            individualProbability.values[i] = (i != evidence.getState(variable)) ? 0.0 : 1.0;
        }
        return individualProbability;
    }

    /**
     * Prunes the <code>net</code> (which would probably has been pruned before
     * in the case of computation of marginal probabilities). After that, it
     * projects the evidence in the pruned net and eliminates the variables that
     * does not belong to <code>queryVariables</code> or to the
     * <code>evidence</code> variables. When this finishes the method multiplies
     * the remaining potentials and returns them.
     *
     * @param purpose
     * @param queryVariables
     *            <code>ArrayList</code> of <code>Variable</code>.
     * @param evidence
     *            <code>EvidenceCase</code>.
     * @return One potential with the <code>variablesOfInterest</code>
     *         probability table.
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    protected TablePotential getJointProbabilityOrUtility(ProbNet net, InferencePurpose purpose,
                                                          List<Variable> queryVariables, EvidenceCase evidence)
            throws UnexpectedInferenceException, IncompatibleEvidenceException {

        if (inferenceState == InferenceState.PRERESOLUTION) {
            try {
                resolveNetworkIfThereAreDecisionsWithoutPolicy();
            } catch (WrongCriterionException e) {
                e.printStackTrace();
            }
            setInferenceStateAndInitializeStructures(InferenceState.POSTRESOLUTION);
        }

        return performInference(net, purpose, queryVariables, evidence);
    }

    /**
     * Removes constant potentials (only have one value in attribute values)
     *
     * @param projectedTablePotentials
     * @param purpose
     * @return A list of constant potentials removed from
     *         projectedTablePotentials
     * @throws IncompatibleEvidenceException
     */
    protected Set<TablePotential> removeConstantPotentials(
            Collection<TablePotential> projectedTablePotentials, InferencePurpose purpose)
            throws IncompatibleEvidenceException {
        boolean addToConstantPotentials;
        boolean includeInMDN;
        Set<TablePotential> constantPotentials = new HashSet<TablePotential>();
        List<TablePotential> toRemove = new ArrayList<TablePotential>();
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
     * @param potential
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
     * @param potential
     * @return True if and only if the potential has to be added to the list of
     *         constant potentials. It also detects 0 in probability potentials
     *         and then throws IncompatibleEvidenceException
     * @throws IncompatibleEvidenceException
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
            for (int i = 0; (i < additionalConstraints.size()) && isApplicable; i++) {
                PNConstraint pnConstraint = additionalConstraints.get(i);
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

        ProbNet reducedProbNet = null;
        // reducedProbNet = constructAuxiliaryNetwork(probNet);
        reducedProbNet = probNet;
        List<Variable> queryVariables = new ArrayList<Variable>();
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
        resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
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

    protected void recordStatistics() {
    }
}