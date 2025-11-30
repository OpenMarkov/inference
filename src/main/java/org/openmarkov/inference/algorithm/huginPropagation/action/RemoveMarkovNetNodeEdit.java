/*
 * Copyright (c) CISIAD, UNED, Spain,  2019. Licensed under the GPLv3 licence
 * Unless required by applicable law or agreed to in writing,
 * this code is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OF ANY KIND.
 */

package org.openmarkov.inference.algorithm.huginPropagation.action;

import org.openmarkov.core.action.base.PNEdit;
import org.openmarkov.core.action.base.UsesVariable;
import org.openmarkov.core.model.network.Node;
import org.openmarkov.core.model.network.ProbNet;
import org.openmarkov.core.model.network.Variable;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("serial") public class RemoveMarkovNetNodeEdit extends PNEdit implements UsesVariable {
	private Node nodeToDelete;

	public RemoveMarkovNetNodeEdit(ProbNet probNet, Node nodeToDelete) {
		super(probNet);
		this.nodeToDelete = nodeToDelete;
	}

	@Override public Variable getVariable() {
		return nodeToDelete.getVariable();
	}
	
	@Override protected void doEdit() {
		List<Node> siblings = new ArrayList<Node>(nodeToDelete.getSiblings());
		Variable variableToDelete = nodeToDelete.getVariable();
		for (Node sibling : siblings) {
			probNet.removeLink(nodeToDelete, sibling, false);
		}
		probNet.removeNode(probNet.getNode(variableToDelete));
		// marry siblings
		probNet.marry(new ArrayList<Node>(siblings));
	}
}
