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
import org.openmarkov.core.exception.NormalizeNullVectorException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.exception.UnexpectedInferenceException;
import org.openmarkov.core.exception.WrongCriterionException;
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.PosteriorValues;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.Finding;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.State;
import org.openmarkov.core.model.network.TemporalNetOperations;
import org.openmarkov.core.model.network.UtilityOperations;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.NoMixedParents;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.constraint.OnlyChanceNodes;
import org.openmarkov.core.model.network.constraint.PNConstraint;
import org.openmarkov.core.model.network.potential.DeltaPotential;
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
import org.openmarkov.inference.tasks.TaskUtilities;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

import java.util.ArrayList;
import java.util.Arrays;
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

public class VEPosteriorValues extends PosteriorValues {

    private VariableEliminationCore variableEliminationCore = null;

    private EvidenceCase networkPreResolutionEvidence;
    private EvidenceCase networkPostResolutionEvidence;

    //TODO: remove?
    private HashMap<Variable, Potential> strategy;

    HashMap<Variable, TablePotential> posteriorValues = new HashMap<>();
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

    public Map<? extends Variable, ? extends Potential> getStrategy() throws UnexpectedInferenceException {
        return variableEliminationCore.getStrategy();
    }

    public TablePotential getGlobalUtility()
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getProbability() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }


    public TablePotential getUtility()
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return variableEliminationCore.getUtility();
    }

    public TablePotential getJointProbability(List<Variable> interestVariables)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null; //variableEliminationCore.getProbability(interestVariables);
    }

    public HashMap<Variable, TablePotential> getPosteriorValues()
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return posteriorValues;
    }

    //@Override
    public HashMap<Variable, TablePotential> getProbsAndUtilities(List<Variable> variablesOfInterest)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    public VEPosteriorValues(ProbNet network, List<Variable> variablesOfInterest)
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
    public VEPosteriorValues(ProbNet network, List<Variable> variablesOfInterest,
                             EvidenceCase preResolutionEvidence,
                             EvidenceCase postResolutionEvidence)
            throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        super(network);

        ProbNet preprocessedNetwork;
        ProbNet markovNetworkInference;

        this.probNet = network.copy();
        networkPreResolutionEvidence = new EvidenceCase(preResolutionEvidence);
        networkPostResolutionEvidence = new EvidenceCase(postResolutionEvidence);
        pNESupport = probNet.getPNESupport();
        //setInferenceStateAndInitializeStructures(InferenceState.PRERESOLUTION);
        setConditioningVariables(new ArrayList<Variable>());
        useCoalescedInterventions = true;
        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);
        setPreResolutionEvidence(networkPreResolutionEvidence);
        setPostResolutionEvidence(networkPostResolutionEvidence);

        checkNetworkConsistency();
        checkEvidenceConsistency();
        checkPoliciesConsistency();
        probNet = TaskUtilities.expandNetwork(probNet,isTemporal);
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet,getPreResolutionEvidence());
        probNet = TaskUtilities.addPoliciesImposedByUser(probNet);
        probNet = TaskUtilities.applyTransitionTime(probNet,isTemporal);
        probNet = TaskUtilities.applyDiscounts(probNet,isTemporal);
        probNet = TaskUtilities.scaleUtilities(probNet);
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet,getPreResolutionEvidence());
        resolveNetwork();
        TaskUtilities.addPoliciesFromResolution(probNet);
        probNet = TaskUtilities.extendPostResolutionEvidence(probNet,getPostResolutionEvidence());
        probNet = TaskUtilities.removeSuperValueNodes(probNet,getJoinResolutionEvidence());

        List<Variable> variablesOfInterestBelongToEvidence = new ArrayList<>();
        EvidenceCase evidence = getJoinResolutionEvidence();
        List<Variable> evidenceVariables = getJoinResolutionEvidence().getVariables();

        if (variablesOfInterest != null) {
            for (Variable variableOfInterest : variablesOfInterest) {
                if (evidenceVariables.contains(variableOfInterest)) {
                    variablesOfInterestBelongToEvidence.add(variableOfInterest);
                }
                else {
                    preprocessedNetwork = probNet.copy();
                    preprocessedNetwork = pruneNetwork(preprocessedNetwork, variableOfInterest);
                    markovNetworkInference = ProjectTablesAndBuildMarkovDecisionNetwork(preprocessedNetwork, evidence);
                    InvokeVariableEliminationCore(markovNetworkInference, evidence, variableOfInterest);
                }
            }
        }

        // We need to create a potential for each variable of interest that belongs to the evidence need
        TablePotential probPotential = null;
        DeltaPotential deltaPotential;
        for (Variable variable : variablesOfInterestBelongToEvidence) {
            deltaPotential =  new DeltaPotential(Collections.singletonList(variable),
                    PotentialRole.CONDITIONAL_PROBABILITY,new State(evidence.getFinding(variable).getState()));
            try {
                probPotential = deltaPotential.tableProject(new EvidenceCase(), null).get(0);
                probPotential.setPotentialRole(PotentialRole.CONDITIONAL_PROBABILITY);

            } catch (NonProjectablePotentialException | WrongCriterionException e) {
                e.printStackTrace();
            }
            posteriorValues.put(variable,probPotential);
        }
        //TODO: should this step be moved to the core?
        //completeStrategyWithUniformPoliciesIfNecessary();
    }

    private void resolveNetwork() {
        List<Node> decisionNodes = probNet.getNodes(NodeType.DECISION);
        // If there are any remaining decision nodes in the network, they do not have imposed policies
        try {
            if (!TaskUtilities.hasOnlyChanceNodes(probNet) && TaskUtilities.hasDecisions(probNet)) {
                VEResolution veResolution = new VEResolution(probNet, getPreResolutionEvidence());
                for (Node decisionNode : decisionNodes) {
                    decisionNode.setPotential(veResolution.getOptimizedPolicy(probNet.getVariable(decisionNode.getName())));
                }
            }
        } catch (NodeNotFoundException | IncompatibleEvidenceException | UnexpectedInferenceException | NotEvaluableNetworkException e) {
            e.printStackTrace();
        }
    }

    private void InvokeVariableEliminationCore(ProbNet network, EvidenceCase evidence, Variable variableOfInterest) {
        // Conditioning variables
        List<Variable> conditioningVariables = getConditioningVariables();

        // Build list of variables to eliminate
        List<Variable> variablesToEliminate = probNet.getChanceAndDecisionVariables();
        variablesToEliminate.remove(variableOfInterest);
        //TODO: eliminate the observable variables (DANs)

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(network, new ArrayList<Variable>(),
                evidence.getVariables(), conditioningVariables, variablesToEliminate);

        try {
            variableEliminationCore = new VariableEliminationCore(network, heuristic);
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }

        TablePotential posteriorValue;
        if (probNet.getNode(variableOfInterest).getNodeType() == NodeType.UTILITY) {
            posteriorValue= variableEliminationCore.getUtility();
        } else {
            posteriorValue = variableEliminationCore.getProbability();
            try {
                if (posteriorValue != null) {
                    DiscretePotentialOperations.normalize(posteriorValue);
                }
            } catch (NormalizeNullVectorException e) {
                e.printStackTrace();
            }
        }
        posteriorValues.put(variableOfInterest, posteriorValue);
    }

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

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        return variableEliminationCore.getOptimizedPolicy(decisionVariable);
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
        List<List<Variable>> projectedOrderVariables = BasicOperations.projectPartialOrder(
                this.probNet, queryVariables, evidenceVariables, conditioningVariables, variablesToEliminate);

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

    //TODO: maintain? refactor?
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
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException,
            UnexpectedInferenceException {
        Intervention optimalInterv;
        //resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        Intervention[] interventions = getUtility().interventions;
        optimalInterv = (interventions!=null)?interventions[0]:null;
        return optimalInterv;
    }

    public boolean checkNetworkConsistency() throws NotEvaluableNetworkException {
        if (!isEvaluable(probNet)) {
            throw new NotEvaluableNetworkException("Not evaluable (VEResolution)");
        } else {
            return true;
        }
    }

    //TODO: implement the method (and move it to TaskUtilities?)
    public boolean checkEvidenceConsistency() {
        return true;
    }

    //TODO: implement the method (and move it to TaskUtilities?)
    public boolean checkPoliciesConsistency() {
        return true;
    }

    private ProbNet pruneNetwork(ProbNet preprocessedNetwork, Variable variableOfInterest) {
        //Prune all the nodes except the variable of interest and its ancestors (and the corresponding findings).
        List<Variable> variablesNotToBePruned = new ArrayList<>();
        variablesNotToBePruned.add(variableOfInterest);
        for (Node node : ProbNetOperations.getNodeAncestors(preprocessedNetwork.getNode(variableOfInterest))) {
            variablesNotToBePruned.add(node.getVariable());
        }
        try {
            for (Finding finding : getJoinResolutionEvidence().getFindings()) {
                if (!variablesNotToBePruned.contains(finding.getVariable())) {
                    variablesNotToBePruned.add(finding.getVariable());
                }
            }
            return ProbNetOperations.getPruned(preprocessedNetwork, variablesNotToBePruned, getJoinResolutionEvidence());
        } catch (IncompatibleEvidenceException e) {
            e.printStackTrace();
        }
        return null;
    }

}