package org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.ceanalysis;

import org.openmarkov.core.exception.IncompatibleEvidenceException;
import org.openmarkov.core.exception.NonProjectablePotentialException;
import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.core.DANDecompositionIntoSymmetricDANsInference;

public class DANDecompositionIntoSymmetricDANsCEA extends DANCEAnalysis {
    
    public DANDecompositionIntoSymmetricDANsCEA(ProbNet network) throws NonProjectablePotentialException, IncompatibleEvidenceException, NotEvaluableNetworkException.NotApplicableNetwork, NotEvaluableNetworkException.UnsatisfiedContraints {
        this(network, null);
    }
    
    public DANDecompositionIntoSymmetricDANsCEA(ProbNet probNet, EvidenceCase evidenceCase) throws NonProjectablePotentialException, IncompatibleEvidenceException, NotEvaluableNetworkException.NotApplicableNetwork, NotEvaluableNetworkException.UnsatisfiedContraints {
        inferenceProcess = new DANDecompositionIntoSymmetricDANsInference(probNet, true);
    }
    
}
