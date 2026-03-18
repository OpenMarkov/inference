/*
 * Copyright (c) CISIAD, UNED, Spain,  2019. Licensed under the GPLv3 license
 * Unless required by applicable law or agreed to in writing,
 * this code is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.algorithm.variableElimination.tasks;

import org.openmarkov.core.exception.ConstraintViolatedException;
import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.NonProjectablePotentialException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.inference.tasks.CEAnalysis;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.modelUncertainty.AxisVariation;
import org.openmarkov.core.model.network.modelUncertainty.SystematicSampling;
import org.openmarkov.core.model.network.modelUncertainty.UncertainParameter;
import org.openmarkov.core.model.network.potential.GTablePotential;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;

/**
 * @author jperez-martin
 */
public class VECESensAnSpider extends VariableElimination  {	
	
	private Collection<GTablePotential> ceaResults = null;	
	private int iterations;
	private Variable decisionVariable;	
	private List<UncertainParameter> uncertainParameters;	
	private AxisVariation axisVariation;	
	private HashMap<UncertainParameter, List<GTablePotential>> uncertainParametersPotentials;	

	/**
	 * @param network a symmetric network having at least two criteria (and usually decisions and utility nodes)
	 */
    public VECESensAnSpider(ProbNet network) throws NotEvaluableNetworkException.NotApplicableNetwork, NotEvaluableNetworkException.UnsatisfiedConstraints, ConstraintViolatedException {
		super(network);		
	}
	
	/**
	 * obtains for each parameter the potentials for each iteration.
	 * Each iteration is a point at which the uncertainty interval is divided 
	 * 
	 */
    private void resolve() throws NonProjectablePotentialException, IncompatibleEvidenceException, NotEvaluableNetworkException.NotApplicableNetwork, NotEvaluableNetworkException.UnsatisfiedConstraints, ConstraintViolatedException {
		
		uncertainParametersPotentials = new HashMap<UncertainParameter, List<GTablePotential>>();
		
		ProbNet probnet  =probNet.copy();		
		
		for (UncertainParameter uncertainParameter : uncertainParameters)  {
			
			List<GTablePotential> ceaResults = new ArrayList<>();
			double hMin = axisVariation.getMinValue(uncertainParameter);
			double hMax = axisVariation.getMaxValue(uncertainParameter);
			String iterationVariableName = "***Iteration***";
			
			for (int i = 0; i <= (iterations+1); ++i) {
				ProbNet net = SystematicSampling.networkSample(probnet, uncertainParameter, hMin, hMax,
					iterations, iterationVariableName, i);
                System.out.println(net.getPotentials());
                CEAnalysis veEvaluation = new VECEAnalysis(net);
				veEvaluation.setPreResolutionEvidence(getPreResolutionEvidence());
				veEvaluation.setDecisionVariable(this.decisionVariable);
				if(i<=iterations) {
					ceaResults.add(veEvaluation.getUtility());
				}							
			}
			uncertainParametersPotentials.put(uncertainParameter, ceaResults);			
		}
	}		
						
	/**
	 * Gets for a parameter as many potentials as iterations
	 * 
	 **/
	public HashMap<UncertainParameter, List<GTablePotential>> getCEPotentials()
            throws NonProjectablePotentialException, IncompatibleEvidenceException, NotEvaluableNetworkException.NotApplicableNetwork, NotEvaluableNetworkException.UnsatisfiedConstraints, ConstraintViolatedException {
		resolve();
		return uncertainParametersPotentials;
	}
	
	/**
	 * 
	 * @param decisionSelected
	 */
	//@Override ????????
	public void setDecisionVariable(Variable decisionSelected) {
		this.decisionVariable = decisionSelected;
	}		
	
	public void setNumIterations(int numSimulations) {
		this.iterations = numSimulations;
	}
	
	public void setUncertainParameters(List<UncertainParameter> uncertainParameters) {
		this.uncertainParameters = uncertainParameters;
	}
	
	public void setAxisVariation(AxisVariation axisVariation) {
		this.axisVariation = axisVariation;		
	}
}