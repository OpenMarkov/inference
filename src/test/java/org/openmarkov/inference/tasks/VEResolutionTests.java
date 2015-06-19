/*
 * Copyright 2015 CISIAD, UNED, Spain Licensed under the European Union Public
 * Licence, version 1.1 (EUPL) Unless required by applicable law, this code is
 * distributed on an "AS IS" basis, WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.tasks;

import junit.framework.Test;
import junit.framework.TestSuite;

import static org.junit.Assert.assertTrue;

import org.openmarkov.core.exception.NotEvaluableNetworkException;
import org.openmarkov.core.inference.InferenceResolutionTaskBNTest;
import org.openmarkov.core.inference.tasks.Resolution;
import org.openmarkov.core.model.network.EvidenceCase;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.inference.tasks.VariableElimination.VEResolution;

/**
 * Unit test for VEResolution.
 */
public class VEResolutionTests extends InferenceResolutionTaskBNTest {

    /**
     * @return the suite of tests being tested
     */
    public static Test suite()
    {
        return new TestSuite( VEResolutionTests.class );
    }

    /**
     * Rigourous Test :-)
     */
    public void testApp()
    {
        assertTrue( true );
    }

    @Override
    public Resolution buildInferenceTask(ProbNet probNet) throws NotEvaluableNetworkException {
        return new VEResolution(probNet, new EvidenceCase());
    }
}
