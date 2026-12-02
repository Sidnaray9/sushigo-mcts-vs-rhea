/*
 * Adapted from players.basicMCTS in the TAG Tabletop Games Framework
 * (https://github.com/GAIGResearch/TabletopGames, MIT License; see THIRD_PARTY_NOTICES.md).
 * Modifications: package renamed to players.basicMCTSbias; copy() does not copy the player name.
 */
package players.basicMCTSbias;


import core.AbstractGameState;
import core.AbstractPlayer;
import core.actions.AbstractAction;
import core.interfaces.IStateHeuristic;
import players.basicMCTSbias.BasicMCTSParams;
import players.basicMCTSbias.BasicTreeNode;

import java.util.List;
import java.util.Random;


/**
 * This is a simple version of MCTS that may be useful for newcomers to TAG and MCTS-like algorithms
 * It strips out some of the additional configuration of MCTSPlayer. It uses BasicTreeNode in place of
 * SingleTreeNode.
 */
public class BasicMCTSPlayer extends AbstractPlayer {

    public BasicMCTSPlayer() {
        this(System.currentTimeMillis());
    }

    public BasicMCTSPlayer(long seed) {
        super(new players.basicMCTSbias.BasicMCTSParams(), "Basic MCTS");
        // for clarity we create a new set of parameters here, but we could just use the default parameters
        parameters.setRandomSeed(seed);
        rnd = new Random(seed);

        // These parameters can be changed, and will impact the Basic MCTS algorithm
        players.basicMCTSbias.BasicMCTSParams params = getParameters();
        params.K = Math.sqrt(2);
        params.rolloutLength = 10;
        params.maxTreeDepth = 5;
        params.epsilon = 1e-6;

    }

    public BasicMCTSPlayer(players.basicMCTSbias.BasicMCTSParams params) {
        super(params, "Basic MCTS");
        rnd = new Random(params.getRandomSeed());
    }

    @Override
    public AbstractAction _getAction(AbstractGameState gameState, List<AbstractAction> actions) {
        // Search for best action from the root
        players.basicMCTSbias.BasicTreeNode root = new players.basicMCTSbias.BasicTreeNode(this, null, gameState, rnd);

        // mctsSearch does all of the hard work
        root.mctsSearch();

        // Return best action
        return root.bestAction();
    }

    @Override
    public players.basicMCTSbias.BasicMCTSParams getParameters() {
        return (players.basicMCTSbias.BasicMCTSParams) parameters;
    }

    public void setStateHeuristic(IStateHeuristic heuristic) {
        getParameters().heuristic = heuristic;
    }


    @Override
    public String toString() {
        return super.toString();
    }

    @Override
    public players.basicMCTSbias.BasicMCTSPlayer copy() {
        return new players.basicMCTSbias.BasicMCTSPlayer((BasicMCTSParams) parameters.copy());
    }
}