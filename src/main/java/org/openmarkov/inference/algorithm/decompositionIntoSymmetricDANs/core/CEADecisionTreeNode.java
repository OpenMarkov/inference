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
import org.openmarkov.core.model.network.potential.TablePotential;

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
	public boolean isBestDecision(DecisionTreeBranch treeBranch) {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public void setOnlyValueForUtility(Potential tablePotential) {
		setUtility(DANOperations.getOnlyValuePotentialCEP((GTablePotential) tablePotential));
	}

	/**
	 * If the CEP has only one interval, it returns a string with the cost and effectiveness 
	 * of that interval. Otherwise, it returns an empty string.
	 * @param df DecimalFormat to format the cost and effectiveness values.
	 * @param addSlashPrefixIfItAddsContent If true, a slash is added at
	 * the beginning of the string if the CEP has only one interval.
	 */
	@Override
	public String formatUtility(DecimalFormat df, boolean addSlashPrefixIfItAddsContent) {
		CEP cep = getUtility();
		String str;
		if (cep.hasStrategyTrees() && cep.getNumIntervals() == 1) {
			str = "";
			if (addSlashPrefixIfItAddsContent) {
				str += " /";
			}
			str += " Cost=" + df.format(cep.getCost(0));
			str += " / Effectiveness=" + df.format(cep.getEffectiveness(0));
		} else {
			str = " ";
		}
		return str;
	}

}
