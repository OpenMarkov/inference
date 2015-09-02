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
    public VETemporalEvolution(ProbNet probNet, Variable temporalVariable, EvidenceCase preResolutionEvidence, Collection<Finding> scenario)
            throws NotEvaluableNetworkException {
        super(probNet);
        this.probNet = probNet.copy();
        this.networkEvidence = new EvidenceCase(preResolutionEvidence);
        this.pNESupport = this.probNet.getPNESupport();

        List<Variable> variablesOfInterest = new ArrayList<>();
        for(int i = 0; i < probNet.getInferenceOptions().getTemporalOptions().getNumberOfSlices(); i++){
            Variable variableInSlice = null;
            try {
                variableInSlice = probNet.getVariable(temporalVariable.getBaseName(), i);
            } catch (NodeNotFoundException e) {
                e.printStackTrace();
            }
            if(variableInSlice != null) {
                variablesOfInterest.add(variableInSlice);
            }
        }

        if(scenario != null && !scenario.isEmpty()){
            try {
                this.networkEvidence.addFindings(scenario);
            } catch (InvalidStateException e) {
                e.printStackTrace();
            } catch (IncompatibleEvidenceException e) {
                e.printStackTrace();
            }
        }

        setConditioningVariables(new ArrayList<Variable>());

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

        try {
            VEPosteriorValues vePosteriorValues = new VEPosteriorValues(this.probNet,variablesOfInterest,this.networkEvidence, new EvidenceCase());
            posteriorValues = vePosteriorValues.getPosteriorValues();
        } catch (IncompatibleEvidenceException e) {
            e.printStackTrace();
        } catch (UnexpectedInferenceException e) {
            e.printStackTrace();
        }
    }

    public boolean checkNetworkConsistency() throws NotEvaluableNetworkException {
        if (!isEvaluable(probNet) || !isTemporal) {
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
        return this.getPosteriorValues();
    }

    @Override
    public Potential getOptimizedPolicy(Variable decisionVariable) throws IncompatibleEvidenceException, UnexpectedInferenceException {
        return null;
    }


}
