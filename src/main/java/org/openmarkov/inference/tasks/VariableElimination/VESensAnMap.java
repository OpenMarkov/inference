package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.NodeNotFoundException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.exception.UnexpectedInferenceException;
import org.openmarkov.core.inference.tasks.SensAnMap;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.modelUncertainty.AxisVariation;
import org.openmarkov.core.model.network.modelUncertainty.SystematicSampling;
import org.openmarkov.core.model.network.modelUncertainty.UncertainParameter;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.potential.operation.DiscretePotentialOperations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Created by Jorge on 19/01/2016.
 */
public class VESensAnMap extends SensAnMap {
    private HashMap<UncertainParameter, TablePotential> uncertainParametersPotentials;

    public VESensAnMap(ProbNet probNet, EvidenceCase preResolutionEvidence,
                       UncertainParameter hUncertainParameter, AxisVariation hAxisVariation,
                       UncertainParameter vUncertainParameter, AxisVariation vAxisVariation,
                       int numberOfIntervals)
            throws NotEvaluableNetworkException {
        this(probNet, preResolutionEvidence, hUncertainParameter, hAxisVariation,
                vUncertainParameter, vAxisVariation, numberOfIntervals, null);
    }

    public VESensAnMap(ProbNet probNet, EvidenceCase preResolutionEvidence,
                       UncertainParameter hUncertainParameter, AxisVariation hAxisVariation,
                       UncertainParameter vUncertainParameter, AxisVariation vAxisVariation,
                       int numberOfIntervals, Variable decisionVariable)
            throws NotEvaluableNetworkException {

        super(probNet);
        uncertainParametersPotentials = new HashMap<>();

        String iterationFirstVariableName = "***Iteration***";
        String iterationSecondVariableName = "***Iteration2***";
        VEResolution veResolution = null;
        double hMin = hAxisVariation.getMinValue(hUncertainParameter);
        double hMax = hAxisVariation.getMaxValue(hUncertainParameter);
        double vMin = vAxisVariation.getMinValue(vUncertainParameter);
        double vMax = vAxisVariation.getMaxValue(vUncertainParameter);

        ProbNet sampledProbNet = SystematicSampling.sampleNetwork(this.probNet, hUncertainParameter, hMin, hMax,
                vUncertainParameter, vMin, vMax, numberOfIntervals, iterationFirstVariableName, iterationSecondVariableName);


        List<Variable> variablesConditioning = new ArrayList<>();
        try {
            variablesConditioning.add(sampledProbNet.getVariable(iterationFirstVariableName));
            variablesConditioning.add(sampledProbNet.getVariable(iterationSecondVariableName));
        } catch (NodeNotFoundException e) {
            e.printStackTrace();
        }

        if(decisionVariable != null) {
            variablesConditioning.add(decisionVariable);
        }

        try {
            veResolution = new VEResolution(sampledProbNet, preResolutionEvidence, variablesConditioning);
        } catch (IncompatibleEvidenceException | UnexpectedInferenceException e) {
            e.printStackTrace();
        }

        // Collect the conditional potential
        TablePotential globalUtility = null;

        try {
            if (veResolution != null) {
                globalUtility = veResolution.getGlobalUtility();
            }

            if (decisionVariable != null && globalUtility != null) {
                // This commented code suppose to fix a problem when the result is conditioned on a decision variable
//                    if (!globalUtility.getVariables().contains(decisionVariable)) {
//                        // Auxiliary list to store the different projected tables of every decision state
//                        HashMap<State, TablePotential> decisionStateProjectedTables = new HashMap<>();
//                        // Auxiliary variable to create the different evidence cases of every decision state
//                        EvidenceCase evidenceCase;
//                        // Variable to store the decision name
//                        String decisionName = decisionVariable.getName();
//                        // Now we iterate over the different decision states
//                        for (State decisionState : decisionVariable.getStates()) {
//                            // The evidence case is initialized
//                            evidenceCase = new EvidenceCase();
//                            // The finding of the state is added to the evidence case
//                            evidenceCase.addFinding(sampledProbNet, decisionName, decisionState.getName());
//                            // And then the projected table is calculated and added to the auxiliary list
//                            decisionStateProjectedTables.put(decisionState, globalUtility.tableProject(evidenceCase, null).get(0));
//                        }
//                        // The size of the array that will be returned is calculated
//                        int decisionStateProjectedTableValuesSize = 0;
//
//                        for (TablePotential decisionStateProjectedTable : decisionStateProjectedTables.values()) {
//                            decisionStateProjectedTableValuesSize += decisionStateProjectedTable.getValues().length;
//                        }
//
//                        // The array is initialized with this size
//                        globalUtilityValues = new double[decisionStateProjectedTableValuesSize];
//                        // Auxiliary variable to concatenate this array with the ones of the projected tables
//                        int decisionStateProjectedTablePosition = 0;
//                        // We iterate over the projected tables
//                        for (TablePotential decisionStateProjectedTable : decisionStateProjectedTables.values()) {
//                            // To concatenate the arrays of the values of the potentials
//                            int length = decisionStateProjectedTable.getValues().length;
//                            System.arraycopy(decisionStateProjectedTable.getValues(), 0, globalUtilityValues,
//                                    decisionStateProjectedTablePosition, length);
//                            decisionStateProjectedTablePosition += length;
//                        }
//
//                    } else {
                globalUtility = DiscretePotentialOperations.reorder(globalUtility, variablesConditioning);
//                        globalUtilityValues = globalUtility.getValues();
//                    }
            }
        } catch (/*NodeNotFoundException | InvalidStateException | WrongCriterionException | NonProjectablePotentialException |*/
                IncompatibleEvidenceException | UnexpectedInferenceException e) {
            e.printStackTrace();
        }

        uncertainParametersPotentials.put(hUncertainParameter, globalUtility);
    }


    public HashMap<UncertainParameter, TablePotential> getUncertainParametersPotentials(){
        return uncertainParametersPotentials;
    }
}
