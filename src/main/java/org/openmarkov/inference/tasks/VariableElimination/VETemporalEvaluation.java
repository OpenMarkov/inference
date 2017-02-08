package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.NonProjectablePotentialException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.exception.UnexpectedInferenceException;
import org.openmarkov.core.exception.WrongCriterionException;
import org.openmarkov.core.inference.BasicOperations;
import org.openmarkov.core.inference.InferenceOptions;
import org.openmarkov.core.inference.MulticriteriaOptions;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.TemporalEvolution;
import org.openmarkov.core.model.network.CEP;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.NodeType;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.ProbNetOperations;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.NoMixedParents;
import org.openmarkov.core.model.network.constraint.NoSuperValueNode;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.constraint.PNConstraint;
import org.openmarkov.core.model.network.potential.GTablePotential;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.type.DecisionAnalysisNetworkType;
import org.openmarkov.core.model.network.type.MIDType;
import org.openmarkov.core.model.network.type.NetworkType;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.tasks.TaskUtilities;
import org.openmarkov.inference.variableElimination.VariableEliminationCore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class VETemporalEvaluation extends TemporalEvolution {

    private VariableEliminationCore variableEliminationCore = null;

    private List<List<TablePotential>> utilityPotentialBySlice = null;
    private List<List<TablePotential>> probabilityPotentialBySlice = null;

    private boolean isUnicriterion;
    /**
     * @param network Probabilistic network to be resolved
     * @param preResolutionEvidence Pre-resolution evidence
     *
     * @throws NotEvaluableNetworkException
     *             Constructor
     * @throws UnexpectedInferenceException
     * @throws IncompatibleEvidenceException
     */
    public VETemporalEvaluation(ProbNet network,
                        EvidenceCase preResolutionEvidence,
                        List<Variable> conditionningVariables)
            throws NotEvaluableNetworkException, IncompatibleEvidenceException, UnexpectedInferenceException {
        super(network);
        this.pNESupport = this.probNet.getPNESupport();
        int numberOfSlices = probNet.getInferenceOptions().getTemporalOptions().getNumberOfSlices();

        this.utilityPotentialBySlice = new ArrayList<>();
        this.probabilityPotentialBySlice = new ArrayList<>();
        for (int i = 0; i <= numberOfSlices; i++) {
            this.utilityPotentialBySlice.add(new ArrayList<TablePotential>());
            this.probabilityPotentialBySlice.add(new ArrayList<TablePotential>());
        }

        setPreResolutionEvidence(preResolutionEvidence);
        if(conditionningVariables == null) {
            conditionningVariables = new ArrayList<>();
            conditionningVariables.addAll(probNet.getVariables(NodeType.DECISION));
        }


        setConditioningVariables(conditionningVariables);

        setHeuristicFactory(new HeuristicFactory() {
            @Override
            public EliminationHeuristic getHeuristic(ProbNet probNet, List<List<Variable>> variables) {
                return new SimpleElimination(probNet, variables);
            }
        });

        isTemporal = !probNet.hasConstraint(OnlyAtemporalVariables.class);
        this.isUnicriterion = probNet.getInferenceOptions().getMultiCriteriaOptions().getMulticriteriaType().equals(MulticriteriaOptions.Type.UNICRITERION);

        checkNetworkConsistency(probNet);
        checkEvidenceConsistency();
        checkPoliciesConsistency();
        probNet = TaskUtilities.expandNetwork(probNet, isTemporal);
        if (!isUnicriterion) {
            probNet = TaskUtilities.scaleUtilitiesCostEffectiveness(probNet);
        }
        probNet = TaskUtilities.extendPreResolutionEvidence(probNet, getPreResolutionEvidence());

        probNet = TaskUtilities.applyDiscounts(probNet, isTemporal);
        if(isUnicriterion) {
            probNet = TaskUtilities.scaleUtilitiesUnicriterion(probNet);
        }
        probNet = TaskUtilities.discretizeNonObservedNumericVariables(probNet, getPreResolutionEvidence());
        probNet = TaskUtilities.removeSuperValueNodes(probNet,getPreResolutionEvidence());

        try {
            tableProjectAndClassifyPotentials(probNet, getPreResolutionEvidence());
        } catch (NonProjectablePotentialException | WrongCriterionException e) {
            e.printStackTrace();
        }

        List<TablePotential> utilityPotentials = evaluateNetwork(probNet, getPreResolutionEvidence());

        String[] arrayValores = null;
        if(isUnicriterion) {
            arrayValores = new String[21];
            for (int i = 0; i < 21; i++) {
                arrayValores[i] = utilityPotentials.get(i).values[0] + ";" + utilityPotentials.get(i).values[1];
            }
        } else {
            arrayValores = new String[21];
            for (int i = 0; i < 21; i++) {
                CEP cep0 = (CEP)((GTablePotential)utilityPotentials.get(i)).elementTable.get(0);
                CEP cep1 = (CEP)((GTablePotential)utilityPotentials.get(i)).elementTable.get(1);
                arrayValores[i] = cep0.getCost(0) + ";" + cep0.getEffectiveness(0) + ";" + cep1.getCost(0) + ";" + cep1.getEffectiveness(0);
            }
        }

        System.out.println(arrayValores);
    }


    /**
     * @param evidenceCase Evidence in that the potentials will be projected
     * @return The potentials of the network projected on the evidence
     * @throws NonProjectablePotentialException
     * @throws WrongCriterionException
     */
    public void tableProjectAndClassifyPotentials(ProbNet probNet, EvidenceCase evidenceCase)
            throws NonProjectablePotentialException, WrongCriterionException {
        List<Potential> originalPotentials = probNet.getSortedPotentials();
        List<TablePotential> projectedPotentials = new ArrayList<>();
        // each original potential may yield several projected potentials;
        List<TablePotential> potentials;
        for (Potential potential : originalPotentials) {
            InferenceOptions inferenceOptions = new InferenceOptions(probNet, null);
            potentials = potential.tableProject(evidenceCase, inferenceOptions, projectedPotentials);

            Variable potentialVariable = potential.getVariable(0);


            if (probNet.getNode(potentialVariable).getNodeType().equals(NodeType.UTILITY)) {
                for (TablePotential projectedPotential : potentials) {
                    if (projectedPotential.getVariables().size() != 0 || projectedPotential.values[0] != 0) {
                        if(!potentialVariable.isTemporal()) {
                            utilityPotentialBySlice.get(0).add(projectedPotential);
                        } else {
                            utilityPotentialBySlice.get(potentialVariable.getTimeSlice()).add(projectedPotential);
                        }
                    }
                }
            } else {
                for (TablePotential projectedPotential : potentials) {
                    if (projectedPotential.getVariables().size() != 0 || projectedPotential.values[0] != 1) {
                        if(!potentialVariable.isTemporal()) {
                            probabilityPotentialBySlice.get(0).add(projectedPotential);
                        } else {
                            probabilityPotentialBySlice.get(potentialVariable.getTimeSlice()).add(projectedPotential);
                        }

                    }
                }
            }
        }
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

        variableEliminationCore = new VariableEliminationCore(network, heuristic, this.isUnicriterion);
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


    /**
     * @return A new <code>ArrayList</code> of <code>PNConstraint</code>.
     */
    protected List<PNConstraint> initializeAdditionalConstraints() {
        List<PNConstraint> constraints = new ArrayList<>();
        constraints.add(new NoMixedParents());
        constraints.add(new NoSuperValueNode());
        return constraints;
    }

    /**
     * @return An <code>ArrayList</code> of <code>NetworkType</code> where the
     *         algorithm can be applied: Bayesian networks and influence
     *         diagrams.
     */
    protected List<NetworkType> initializeNetworkTypesApplicable() {
        List<NetworkType> networkTypes = new ArrayList<>();
        networkTypes.add(MIDType.getUniqueInstance());

        if(probNet.getNetworkType().equals(DecisionAnalysisNetworkType.getUniqueInstance())) {
            if (!ProbNetOperations.hasOrderAsymmetry(probNet) && !ProbNetOperations.hasStructuralAsymmetry(probNet)) {
                networkTypes.add(DecisionAnalysisNetworkType.getUniqueInstance());
            }
        }
        return networkTypes;
    }

    @Override
    public HashMap<Variable, TablePotential> getPosteriorValues() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    public List<TablePotential> evaluateNetwork (ProbNet probNet, EvidenceCase evidenceCase) throws UnexpectedInferenceException, NotEvaluableNetworkException {
        List<TablePotential> utilityPerSlice = new ArrayList<>();
        int numberOfSlices = probNet.getInferenceOptions().getTemporalOptions().getNumberOfSlices();

        ProbNet markovNetworkInference = probNet.buildMarkovDecisionNetwork(probabilityPotentialBySlice.get(0));
        // Add utiltiy potentials of this slice
        ProbNet markovWithUtility = markovNetworkInference.copy();
        for(TablePotential utilityPotential : utilityPotentialBySlice.get(0)) {
            markovWithUtility.addPotential(utilityPotential);
        }

        // Create heuristic instance
        EliminationHeuristic heuristic = heuristicFactory(markovWithUtility, new ArrayList<Variable>(),
                getPreResolutionEvidence().getVariables(),getConditioningVariables(),markovWithUtility.getChanceAndDecisionVariables());
        variableEliminationCore = new VariableEliminationCore(markovWithUtility, heuristic, isUnicriterion);

        utilityPerSlice.add(variableEliminationCore.getUtility());
        variableEliminationCore = null;
        markovWithUtility = null;


        for (int i = 1; i <= numberOfSlices ; i++) {
            // Add probabilities of the slice
            for (TablePotential probabilityPontial : probabilityPotentialBySlice.get(i)) {
                markovNetworkInference.addPotential(probabilityPontial);
            }

            // Make a copy of the network
            markovWithUtility = markovNetworkInference.copy();

            // Add utilities to the copied network
            for(TablePotential utilityPotential : utilityPotentialBySlice.get(i)) {
                markovWithUtility.addPotential(utilityPotential);
            }

            // Evaluate the network and eliminate it
            // Create heuristic instance
            heuristic = heuristicFactory(markovWithUtility, new ArrayList<Variable>(),
                    getPreResolutionEvidence().getVariables(),getConditioningVariables(),markovWithUtility.getChanceAndDecisionVariables());
            variableEliminationCore = new VariableEliminationCore(markovWithUtility, heuristic, isUnicriterion);
            utilityPerSlice.add(variableEliminationCore.getUtility());
            // Delete the network
            variableEliminationCore = null;
            markovWithUtility = null;


            // Remove the probability variables of the previous slice
            List<Variable> variablesToEliminate = new ArrayList<>();
            for (TablePotential potentialToDelete : probabilityPotentialBySlice.get(i-1)) {
                variablesToEliminate.add(potentialToDelete.getVariable(0));
            }

            heuristic = heuristicFactory(markovNetworkInference, new ArrayList<Variable>(),
                    getPreResolutionEvidence().getVariables(), conditioningVariables, variablesToEliminate);
            variableEliminationCore = new VariableEliminationCore(markovNetworkInference, heuristic, isUnicriterion);

            markovNetworkInference = variableEliminationCore.getMarkovDecisionNetwork();

        }

        return utilityPerSlice;
    }
}
