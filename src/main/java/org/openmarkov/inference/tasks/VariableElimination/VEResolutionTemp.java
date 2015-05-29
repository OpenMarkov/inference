/*
 * Copyright 2015 CISIAD, UNED, Spain Licensed under the European Union Public
 * Licence, version 1.1 (EUPL) Unless required by applicable law, this code is
 * distributed on an "AS IS" basis, WITHOUT WARRANTIES OF ANY KIND.
 *//*


package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.action.PNESupport;
import org.openmarkov.core.exception.*;
import org.openmarkov.core.inference.MulticriteriaOptions;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.Resolution;
import org.openmarkov.core.model.network.*;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.potential.operation.DiscretePotentialOperations;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.variableElimination.VariableEliminationScheme;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

*/
/**
 * @author jorgepmartin
 * @author artasom
 *//*

public class VEResolutionTemp implements Resolution {

    */
/** This is a copy of the <code>ProbNet</code> received. *//*

    protected ProbNet probNet = null;
    */
/** Elimination heuristic factory **//*

    protected HeuristicFactory heuristicFactory = null;
    */
/** For undo/redo operations. *//*

    protected PNESupport                  pNESupport;

    */
/**
     * Variables that will not be eliminated during the inference, and therefore all the results
     * contain these variables in the domain.
     *//*

    protected List<Variable> conditioningVariables;

    protected EliminationHeuristic heuristic;

    HashMap<Variable, TablePotential> individualProbabilities;

    */
/**
     * Evidence introduced before the network is resolved.
     * In influence diagrams this is Ezawa's evidence.
     *//*

    private EvidenceCase preResolutionEvidence;

    */
/**
     * Evidence when the network has been resolved.
     * In influence diagrams this is Luque and Diez's evidence.
     *//*

    private EvidenceCase postResolutionEvidence;

    */
/**
     * It indicates if it is allowed to use coalescence in the Interventions obtained from the evaluation
     *//*

    protected boolean useCoalescedInterventions;
    private TablePotential globalUtility;

    public VEResolutionTemp(ProbNet probNet, EvidenceCase evidence) {
        this(probNet,evidence, SimpleElimination.class);
    }

    public VEResolutionTemp(ProbNet probNet, EvidenceCase evidence, Class heuristic) {
        this.probNet = probNet;
        //preResolutionEvidence = new EvidenceCase();
        //postResolutionEvidence = new EvidenceCase();
// Before arriving here, the probnet must have been checked as evaluable by VE
*/
/*        if (!isEvaluable (probNet))
        {
            throw new NotEvaluableNetworkException(probNet.toString ());
        }*//*

        this.probNet = probNet.copy();
        this.pNESupport = this.probNet.getPNESupport();
        //setInferenceStateAndInitializeStructures(InferenceState.PRERESOLUTION);
        this.conditioningVariables = new ArrayList<Variable>();
        this.useCoalescedInterventions = true;
        //TODO: how to work with heuristic as a class?
        //this.heuristic = heuristic;
        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });

        this.individualProbabilities = new HashMap<>()

        this.preResolutionEvidence = evidence;

        try {
            checkIfEvidenceIsCompatible(probNet, evidence);
        } catch (Exception e) {
            System.out.println(e);
        }

        List<Variable> interestVariables = probNet.getVariables();

        TablePotential result;

        for (Variable variable : interestVariables) {

            if (evidence.contains(variable)) {
                result = constructEvidenceTablePotential(variable, evidence);
            } else {
                NodeType nodeType = net.getNode(variable).getNodeType();
                InferencePurpose purpose = (nodeType == NodeType.UTILITY) ? InferencePurpose.POSTERIOR_UTIL
                        : InferencePurpose.POSTERIOR_PROB;
                result = getJointProbabilityOrUtility(net, purpose, Arrays.asList(variable), evidence);
            }

            individualProbabilities.put(variable,result);
        }


        ---

        if (inferenceState == InferenceState.PRERESOLUTION) {
            try {
                resolveNetworkIfThereAreDecisionsWithoutPolicy();
            } catch (WrongCriterionException e) {
                e.printStackTrace();
            }
            setInferenceStateAndInitializeStructures(InferenceState.POSTRESOLUTION);
        }

        return performInference(net, purpose, queryVariables, evidence);


        ---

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


        [[[[[[

        --

                PartialOrder partialOrder = markovNetworkInference.getPartialOrder();
        List<List<Variable>> projectedOrderVariables = partialOrder.projectPartialOrder(
                queryVariables, evidenceVariables, conditioningVariables,variablesToEliminate);

        return heuristicFactory.getHeuristic(markovNetworkInference, projectedOrderVariables);

        ---

        ]]]]]]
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


    private ProbNet preprocessProbnet(ProbNet probNet, EvidenceCase evidence){
        ProbNet copyProbNet = probNet.deepCopy();
        ProbNet expandedProbNet = copyProbNet;

        if(!probNet.hasConstraint(OnlyAtemporalVariables.class)) {
            expandedProbNet = TemporalNetOperations.expandNetwork(copyProbNet);
            try {
                evidence.extendEvidence(expandedProbNet);
            } catch (IncompatibleEvidenceException | InvalidStateException | WrongCriterionException e) {
                e.printStackTrace();
            }
        }

        // Convert numeric variables
        expandedProbNet = ProbNetOperations.convertNumericalVariablesToFS(expandedProbNet, evidence);

        if(!probNet.hasConstraint(OnlyAtemporalVariables.class)) {
            TemporalNetOperations.applyDiscountToUtilityNodes(expandedProbNet);
            TemporalNetOperations.applyTransitionTime(expandedProbNet);
        }

        if(probNet.getInferenceOptions().getMultiCriteriaOptions().getMulticriteriaType() == MulticriteriaOptions.Type.UNICRITERION){
            UtilityOperations.transformToUnicriterion(expandedProbNet);
        }


        return expandedProbNet;
    }

    public void setHeuristicFactory(HeuristicFactory heuristicFactory) {
        this.heuristicFactory = heuristicFactory;
    }

    public TablePotential getGlobalUtility () {
        //resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        return globalUtility;
    }

    public Intervention getOptimalStrategy() {
        Intervention optimalInterv;
        //resolveNetworkIfPreResolutionState(InferencePurpose.STRATEGY_AND_MEU);
        Intervention[] interventions = globalUtility.interventions;
        optimalInterv = (interventions!=null)?interventions[0]:null;
        return optimalInterv;
    }

    public TablePotential getJointProbability(List<Variable> interestVariables)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {

        EvidenceCase evidence = new EvidenceCase(); //joinPreAndPostResolutionEvidence();

        // Calculate intersections of interest and evidence variable sets
        List<Variable> interestVariablesWithEvidence = new ArrayList<Variable>(interestVariables);
        interestVariablesWithEvidence.retainAll(evidence.getVariables());
        List<Variable> evidencelessInterestVariables = new ArrayList<>(interestVariables);
        evidencelessInterestVariables.removeAll(evidence.getVariables());

        TablePotential jointProbability = new TablePotential(null); //getJointProbabilityOrUtility(probNet,
                //InferencePurpose.POSTERIOR_PROB, evidencelessInterestVariables, evidence);
        List<TablePotential> potentialsToMultiply = new ArrayList<>();
        potentialsToMultiply.add(jointProbability);
        //for (Variable intersectionVariable : interestVariablesWithEvidence) {
        //    potentialsToMultiply
        //            .add(constructEvidenceTablePotential(intersectionVariable, evidence));
        //}
        return DiscretePotentialOperations.multiply(potentialsToMultiply);
    }

    //TODO: brought froom VE. Remove from there? Removable
    */
/**
     * Checks if the evidence is compatible with the network (structure and
     * potentials)
     *
     * @param net
     * @param evidence
     * @throws IncompatibleEvidenceException
     * @throws UnexpectedInferenceException
     *//*

    private void checkIfEvidenceIsCompatible(ProbNet net, EvidenceCase evidence)
            throws IncompatibleEvidenceException, UnexpectedInferenceException {
*/
/*        if (evidence.getFindings().size() < net.getChanceAndDecisionVariables().size()) {
            TablePotential jointProbability = getJointProbabilityOrUtility(net,
                    InferencePurpose.POSTERIOR_PROB, evidence.getVariables(), new EvidenceCase());
            if (jointProbability.getValue(evidence) <= 0.0) {
                throw new IncompatibleEvidenceException(
                        "The probability of the introduced evidence is 0.0");
            }
        }*//*

    }



}
*/
