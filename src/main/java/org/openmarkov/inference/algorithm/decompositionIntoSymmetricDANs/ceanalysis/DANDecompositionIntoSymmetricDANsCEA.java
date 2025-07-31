package org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.ceanalysis;

import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.core.DANDecompositionIntoSymmetricDANsInference;

public class DANDecompositionIntoSymmetricDANsCEA extends DANCEAnalysis {

	public DANDecompositionIntoSymmetricDANsCEA(ProbNet network) {
		this(network,null);
	}

	public DANDecompositionIntoSymmetricDANsCEA(ProbNet probNet, EvidenceCase evidenceCase) {
		try {
			inferenceProcess = new DANDecompositionIntoSymmetricDANsInference(probNet,true);
		} catch (NotEvaluableNetworkException.NotApplicableNetwork|NotEvaluableNetworkException.UnsatisfiedContraints e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		}
	}

}
