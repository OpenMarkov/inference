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

    // ** OUTPUTS OF THE RESOLUTION PHASE **//
    private HashMap<Variable, Potential> strategy;
    private TablePotential globalUtility;

    private EvidenceCase networkEvidence;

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
        this.networkEvidence = new EvidenceCase(evidence);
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

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);

        checkNetworkConsistency();
        checkEvidenceConsistency();
        checkPoliciesConsistency();
        probNet = TaskUtilities.expandNetwork(probNet, isTemporal);
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet, networkEvidence);
        //TODO: Imposed policies by user???
        probNet = TaskUtilities.applyTransitionTime(probNet, isTemporal);
        probNet = TaskUtilities.applyDiscounts(probNet, isTemporal);
        probNet = TaskUtilities.scaleUtilities(probNet);
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet, networkEvidence);
        probNet = TaskUtilities.removeSuperValueNodes(probNet,networkEvidence);
        ProbNet markovNetworkInference = TaskUtilities.ProjectTablesAndBuildMarkovDecisionNetwork(probNet, networkEvidence);
        InvokeVariableEliminationCore(markovNetworkInference, networkEvidence);
        //TODO: should this step be moved to the core?
        //completeStrategyWithUniformPoliciesIfNecessary();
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

    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException,
            UnexpectedInferenceException {
        Intervention optimalInterv;
        //resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        Intervention[] interventions = globalUtility.interventions;
        optimalInterv = (interventions!=null)?interventions[0]:null;
        return optimalInterv;
    }

    @Override
    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

}