package games.sushigo;

import core.AbstractGameState;
import core.interfaces.IStateHeuristic;
import evaluation.optimisation.TunableParameters;

/**
 * Phase-aware hybrid of the rule-based and probabilistic heuristics.
 *
 * Blends the two by hand size: with 8 or more cards in hand it uses only the rule-based score
 * (robust set-up early in a round); with 4 or fewer it uses only the probabilistic score (precise set
 * completion late in a round); in between it moves linearly from one to the other. Both return values
 * on a similar scale (roughly 0 to 30+), so no normalisation is needed before blending.
 */
public class SushiGoHybridHeuristic extends TunableParameters implements IStateHeuristic {

    private final IStateHeuristic ruleBasedHeuristic = new SushiGoRuleBasedHeuristic();
    private final IStateHeuristic probabilisticHeuristic = new SushiGoProbabilisticHeuristic();

    // Hand size at or above upperBound: rule-based only. At or below lowerBound: probabilistic only.
    private final int upperBound = 8;
    private final int lowerBound = 4;

    public SushiGoHybridHeuristic() {}

    @Override
    public void _reset() {}

    @Override
    public double evaluateState(AbstractGameState gs, int playerId) {
        SGGameState sgs = (SGGameState) gs;
        int handSize = sgs.getPlayerHands().get(playerId).getSize();

        double ruleScore = ruleBasedHeuristic.evaluateState(gs, playerId);
        double probScore = probabilisticHeuristic.evaluateState(gs, playerId);

        // Blending weight alpha: 0 = rule-based only, 1 = probabilistic only
        double alpha;
        if (handSize >= upperBound) {
            alpha = 0.0;
        } else if (handSize <= lowerBound) {
            alpha = 1.0;
        } else {
            // linear hand-over: the smaller the hand, the more weight on the probabilistic score
            alpha = (double) (upperBound - handSize) / (upperBound - lowerBound);
        }

        double blendedScore = alpha * probScore + (1 - alpha) * ruleScore;

        return blendedScore / 40; // rescaled to align with the value range the MCTS search uses
    }

    @Override
    protected SushiGoHybridHeuristic _copy() {
        return new SushiGoHybridHeuristic();
    }

    @Override
    protected boolean _equals(Object o) {
        return o instanceof SushiGoHybridHeuristic;
    }

    @Override
    public SushiGoHybridHeuristic instantiate() {
        return this._copy();
    }
}
