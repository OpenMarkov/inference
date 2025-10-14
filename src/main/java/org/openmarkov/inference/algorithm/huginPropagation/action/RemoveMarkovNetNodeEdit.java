/*
 * Copyright (c) CISIAD, UNED, Spain,  2019. Licensed under the GPLv3 licence
 * Unless required by applicable law or agreed to in writing,
 * this code is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.algorithm.huginPropagation.action;

import org.openmarkov.core.action.base.PNEdit;
import org.openmarkov.core.action.base.SimplePNEdit;
import org.openmarkov.core.action.base.UsesVariable;
import org.openmarkov.core.exception.ConstraintViolatedException;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("serial") public class RemoveMarkovNetNodeEdit extends SimplePNEdit implements UsesVariable {
	private Node nodeToDelete;

	public RemoveMarkovNetNodeEdit(ProbNet probNet, Node nodeToDelete) {
		super(probNet);
		this.nodeToDelete = nodeToDelete;
	}

	@Override public Variable getVariable() {
		return nodeToDelete.getVariable();
	}

	@Override public void doEdit() {
		List<Node> siblings = new ArrayList<Node>(nodeToDelete.getSiblings());
		Variable variableToDelete = nodeToDelete.getVariable();
		for (Node sibling : siblings) {
			probNet.removeLink(nodeToDelete, sibling, false);
		}
		probNet.removeNode(probNet.getNode(variableToDelete));
		// marry siblings
		probNet.marry(new ArrayList<Node>(siblings));
	}
    
    @Override public void doEdit(ProbNet probNet) throws ConstraintViolatedException {
        this.checkConstraintsWillBeMet();
		PNEdit.startEdit(this, probNet);
		this.doEdit();
		PNEdit.endEdit(this);
	}
}
