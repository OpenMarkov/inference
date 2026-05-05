package org.openmarkov.inference.algorithm.decompositionIntoSymmetricDANs.core;

import java.text.DecimalFormat;

import org.openmarkov.core.model.decisiontree.DecisionTreeBranch;
import org.openmarkov.core.model.decisiontree.DecisionTreeNode;
import org.openmarkov.core.model.network.CEP;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;
import org.openmarkov.core.model.network.potential.GTablePotential;
import org.openmarkov.core.model.network.potential.Potential;

/**
 * This class represents a node of the decision tree used in the evaluation of a DAN with CEPs. It extends the class
 * DecisionTreeNode, and it is used to store the CEPs resulting from the evaluation of the branches of the decision tree.
 *
 * @author Manuel Arias
 *
 */
public class CEADecisionTreeNode extends DecisionTreeNode<CEP> {
    
    // Constructors
    public CEADecisionTreeNode(Node node) {
        super(node);
        // TODO Auto-generated constructor stub
    }
    
    public CEADecisionTreeNode(Node node, ProbNet dan) {
        super(node, dan);
    }
    
    public CEADecisionTreeNode(Variable variable, ProbNet dan) {
        super(variable, dan);
    }
    
    @Override
    public boolean isBestDecision(DecisionTreeBranch<CEP> treeBranch) {
        // In cost-effectiveness analysis there is no single "best" decision:
        // the optimal choice depends on the willingness-to-pay threshold.
        return false;
    }
    
    @Override
    public void setOnlyValueForUtility(Potential tablePotential) {
        setUtility(DANOperations.getOnlyValuePotentialCEP((GTablePotential) tablePotential));
    }
    
    /**
     * Returns a string with the cost and effectiveness of the CEP intervals.
     * For a single interval, shows "Cost=X / Effectiveness=Y".
     * For multiple intervals, shows each interval with its threshold range.
     *
     * @param df                            DecimalFormat to format the cost and effectiveness values.
     * @param addSlashPrefixIfItAddsContent If true, a slash is added at
     *                                      the beginning of the string.
     */
    @Override
    public String formatUtility(DecimalFormat df, boolean addSlashPrefixIfItAddsContent) {
        CEP cep = getUtility();
        if (!cep.hasStrategyTrees()) {
            return " ";
        }
        String out = "";
        if (addSlashPrefixIfItAddsContent) {
            out += " /";
        }
        int numIntervals = cep.getNumIntervals();
        if (numIntervals == 1) {
            out += " Cost=" + df.format(cep.getCost(0)) + " / Effectiveness=" + df.format(cep.getEffectiveness(0));
        } else {
            double[] thresholds = cep.getThresholds();
            for (int i = 0; i < numIntervals; i++) {
                if (i > 0) {
                    out += " |";
                }
                out += " λ∈[";
                if (i == 0) {
                    out += df.format(cep.getMinThreshold());
                } else {
                    out += df.format(thresholds[i - 1]);
                }
                out += ",";
                if (i == numIntervals - 1) {
                    if (cep.getMaxThreshold() == Double.POSITIVE_INFINITY) {
                        out += "∞";
                    } else {
                        out += df.format(cep.getMaxThreshold());
                    }
                } else {
                    out += df.format(thresholds[i]);
                }
                out += "): C=" + df.format(cep.getCost(i))
                        + "/E=" + df.format(cep.getEffectiveness(i));
            }
        }
        return out.toString();
    }
    
}
