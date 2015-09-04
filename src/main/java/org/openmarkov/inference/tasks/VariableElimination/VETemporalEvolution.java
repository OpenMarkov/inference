package org.openmarkov.inference.tasks.VariableElimination;

import org.openmarkov.core.exception.*;
import org.openmarkov.core.inference.heuristic.EliminationHeuristic;
import org.openmarkov.core.inference.heuristic.HeuristicFactory;
import org.openmarkov.core.inference.tasks.TemporalEvolution;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.Finding;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.constraint.OnlyAtemporalVariables;
import org.openmarkov.core.model.network.potential.Intervention;
import org.openmarkov.core.model.network.potential.Potential;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.inference.heuristic.simpleElimination.SimpleElimination;
import org.openmarkov.inference.tasks.TaskUtilities;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;

/**
 * Created by Jorge on 02/09/2015.
 */
public class VETemporalEvolution extends TemporalEvolution {


    private HashMap<Variable, TablePotential> posteriorValues;
    private EvidenceCase networkEvidence;


    /**
     * @param probNet The network used in the inference
     * @throws NotEvaluableNetworkException
     */
    public VETemporalEvolution(ProbNet network, Variable temporalVariable, EvidenceCase preResolutionEvidence,
                               Variable decisionVariable)
            throws NotEvaluableNetworkException {
        super(network);

        this.networkEvidence = new EvidenceCase(preResolutionEvidence);
        this.pNESupport = this.probNet.getPNESupport();

        this.probNet = TaskUtilities.expandNetwork(this.probNet,true);

        List<Variable> variablesOfInterest = new ArrayList<>();
        for(int i = 0; i <= probNet.getInferenceOptions().getTemporalOptions().getNumberOfSlices(); i++){
            Variable variableInSlice = null;
            try {
                variableInSlice = this.probNet.getVariable(temporalVariable.getBaseName(), i);
            } catch (NodeNotFoundException e) {
                e.printStackTrace();
            }
            if(variableInSlice != null) {
                variablesOfInterest.add(variableInSlice);
            }
        }

        checkNetworkConsistency();
        checkEvidenceConsistency();
        checkPoliciesConsistency();

        try {
            VEPosteriorValues vePosteriorValues = new VEPosteriorValues(this.probNet,variablesOfInterest,this.networkEvidence, new EvidenceCase(), decisionVariable);
            posteriorValues = vePosteriorValues.getPosteriorValues();
        } catch (IncompatibleEvidenceException e) {
            e.printStackTrace();
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }
    }


    @Override
    public Intervention getOptimalStrategy() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getGlobalUtility() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public TablePotential getProbability() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    @Override
    public HashMap<Variable, TablePotential> getPosteriorValues() throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return this.posteriorValues;
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }

    public ProbNet getExpandedNetwork(){
        return this.probNet;
    }


}
