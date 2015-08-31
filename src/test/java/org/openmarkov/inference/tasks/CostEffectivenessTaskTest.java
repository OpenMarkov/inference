package org.openmarkov.inference.tasks;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;
import org.openmarkov.core.inference.MulticriteriaOptions;
import org.openmarkov.core.model.network.*;
import org.openmarkov.core.model.network.potential.GTablePotential;
import org.openmarkov.core.model.network.potential.TablePotential;
import org.openmarkov.core.model.network.type.InfluenceDiagramType;
import org.openmarkov.inference.tasks.VariableElimination.VECostEffectiveness;
import org.openmarkov.inference.variableElimination.model.CEP;
import org.openmarkov.inference.variableElimination.model.UtilCEPs;
import org.openmarkov.inference.variableElimination.operation.CEPotentialOperation;

import java.io.File;
import java.io.InputStream;
import java.util.Arrays;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTable;

/**
 * Created by Jorge on 30/07/2015.
 */
@SuppressWarnings("serial")
public class CostEffectivenessTaskTest extends JFrame {

    @Before
    public void setUp() throws Exception {

    }

    @Test
    public void testMinimalCEA() throws Exception{
        // Constants
        String modelFilePath = "cea" + File.separator +"ID-CEA-minimal.pgmx";
        // Open the file containing the network
        InputStream file = getClass().getClassLoader ().
                getResourceAsStream(modelFilePath);

        ProbNet probNet = buildID_CEA_minimal_pgmx();

        EvidenceCase evidence = new EvidenceCase();

        VECostEffectiveness veCostEffectiveness = new VECostEffectiveness(probNet, evidence);

        TablePotential utility = veCostEffectiveness.getUtility();
        assertNotNull(utility);
        TablePotential globalUtility = veCostEffectiveness.getGlobalUtility();
        assertNotNull(globalUtility);
        assertTrue(globalUtility.getVariables().isEmpty());
        // TODO Probar más cosas
        JPanel jPanel = new javax.swing.JPanel();
        jPanel.add(UtilCEPs.getJTableFromCEP((CEP)((GTablePotential)utility).elementTable.get(0)));
        pack();
    }

    public static ProbNet buildID_CEA_minimal_pgmx () {
        ProbNet probNet = new ProbNet(InfluenceDiagramType.getUniqueInstance());
        probNet.getInferenceOptions().getMultiCriteriaOptions().setMulticriteriaType(MulticriteriaOptions.Type.COST_EFFECTIVENESS);
        Criterion costCriterion = new Criterion("cost");
        costCriterion.setCECriterion(Criterion.CECriterion.Cost);

        Criterion effectivenessCriterion = new Criterion("effectiveness");
        effectivenessCriterion.setCECriterion(Criterion.CECriterion.Effectiveness);

        // Variables
        Variable varTherapy = new Variable("Therapy", "no", "yes");
        Variable varEffectiveness = new Variable("Effectiveness");
        varEffectiveness.setDecisionCriterion(effectivenessCriterion);

        Variable varCost = new Variable("Cost");
        varCost.setDecisionCriterion(costCriterion);

        // Nodes
        Node nodeTherapy= probNet.addNode(varTherapy, NodeType.DECISION);
        Node nodeEffectiveness= probNet.addNode(varEffectiveness, NodeType.UTILITY);
        Node nodeCost= probNet.addNode(varCost, NodeType.UTILITY);

        // Links
        probNet.makeLinksExplicit(false);
        probNet.addLink(nodeTherapy, nodeEffectiveness, true);
        probNet.addLink(nodeTherapy, nodeCost, true);

        // Potentials
        TablePotential potEffectiveness = new TablePotential(varEffectiveness, Arrays.asList(varTherapy));
        potEffectiveness.values = new double[]{0.8, 1.3};
        nodeEffectiveness.setPotential(potEffectiveness);

        TablePotential potCost = new TablePotential(varCost,Arrays.asList(varTherapy));
        potCost.values = new double[]{0, 14000};
        nodeCost.setPotential(potCost);

        // Link restrictions and revealing states
        // Always observed nodes

        return probNet;
    }
}
