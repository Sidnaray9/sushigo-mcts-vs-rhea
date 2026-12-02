package games.sushigo;
import core.AbstractGameState;
import core.components.Counter;
import core.components.Deck;
import core.interfaces.IStateHeuristic;
import evaluation.optimisation.TunableParameters;
import games.sushigo.cards.SGCard;


/**
 * Rule-based Sushi Go state evaluation.
 *
 * Starts from the current game score and adds small, hand-tuned adjustments for set progress:
 * Tempura pairs, Sashimi triples, Dumpling curve, and Wasabi + Nigiri combos. Cards that can no longer
 * complete a set are penalised. Fast and low variance, so it suits the early game.
 */
public class SushiGoRuleBasedHeuristic extends TunableParameters implements IStateHeuristic {

    public SushiGoRuleBasedHeuristic() {
    }

    @Override
    public void _reset() {
    }

    @Override
    public double evaluateState(AbstractGameState gs, int playerId) {

        SGGameState sgs = (SGGameState) gs;
        SGParameters params = (SGParameters) sgs.getGameParameters();

        double score = sgs.getGameScore(playerId);

        Counter tempura_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.Tempura, playerId);
        Counter sashimi_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.Sashimi, playerId);
        Counter dumpling_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.Dumpling, playerId);
        Counter wasabi_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.Wasabi, playerId);
        Counter squid_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.SquidNigiri, playerId);
        Counter salmon_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.SalmonNigiri, playerId);
        Counter egg_played_counter = sgs.getPlayedCardTypes(SGCard.SGCardType.EggNigiri, playerId);
        Deck<SGCard> my_hand = sgs.getPlayerHands().get(playerId);
        int sashimi_in_hand = 0;
        int tempura_in_hand = 0;
        int dumpling_in_hand = 0;
        int wassabi_in_hand = 0;
        int squid_in_hand = 0;
        int salmon_in_hand = 0;
        int egg_in_hand = 0;

        for  (SGCard card : my_hand)
        {
            if (card.type == SGCard.SGCardType.Sashimi) sashimi_in_hand++;
            if (card.type == SGCard.SGCardType.Tempura) tempura_in_hand++;
            if (card.type == SGCard.SGCardType.Dumpling) dumpling_in_hand++;
            if (card.type == SGCard.SGCardType.Wasabi) wassabi_in_hand++;
            if (card.type == SGCard.SGCardType.SquidNigiri) squid_in_hand++;
            if (card.type == SGCard.SGCardType.SalmonNigiri) salmon_in_hand++;
            if (card.type == SGCard.SGCardType.EggNigiri) egg_in_hand++;
        }

        // --- TEMPURA (5 points per pair)
        int tempura_played_count = tempura_played_counter.getValue();
        if (tempura_played_count % 2 != 0) // odd number of tempura played e.g. 1, 3, 5, etc
        {
            if (tempura_in_hand >= 1) // we can complete a pair of 2
            {
                score += params.valueTempuraPair / 2.0; // halfway there! (+2.5)
            }
            else
            {
                // if we can't complete the pair, then we have wasted our tempura card
                // penalize
                score -= 1;
            }
        }
        else    // even number of tempura played e.g. 0, 2, 4, etc
        {
            if (tempura_in_hand >= 2)
            {
                // this is good, but we haven't played any tempura yet (+1)
                score += 1;
            }
            // if less than 2, then we get 0 points
        }

        // --- SASHIMI (10 points per triple)
        int sashimi_played_count = sashimi_played_counter.getValue();
        if (sashimi_played_count % 3 != 0) //  sashimi played: 1, 2, 4, 5, 7, 8, etc
        {
            if (sashimi_in_hand + (sashimi_played_count % 3) >= 3) // we can complete a pair of 3
            {
                // Note: scaled by the Tempura pair value (5), as in all reported runs; valueSashimiTriple was probably intended.
                score += (params.valueTempuraPair / 3.0) * (sashimi_played_count % 3); // progress bonus (+1.67/+3.33)
            }
            else
            {
                // if we can't complete the pair, then we have wasted our sashimi card(s)
                // penalize
                score -= (sashimi_played_count % 3);
            }
        }
        else    // sashimi played: 0, 3, 6, 9, etc
        {
            if (sashimi_in_hand >= 3)
            {
                // this is good, but we haven't played any sashimi yet (+2)
                score += 2;
            }
            // if less than 3, then we get 0 points
        }

        //// --- DUMPLINGS (incremental value)
        int dumpling_played_count = dumpling_played_counter.getValue();
        int[] dumplingValues = params.valueDumpling;
        if (dumpling_played_count > 0 && dumpling_played_count < 5) //  dumpling played: 1, 2, 3, 4
        {
            if (dumpling_in_hand > 0)
            {
                int current_dumpling_value = dumplingValues[Math.min(dumplingValues.length, dumpling_played_count) - 1];
                int expected_dumpling_value = dumplingValues[ Math.min(dumplingValues.length, (dumpling_played_count + dumpling_in_hand))  - 1];
                score += (expected_dumpling_value - current_dumpling_value) - 1;
            }
        }
        else if (dumpling_played_count == 0)   // 0 dumpling played
        {
            if (dumpling_in_hand > 0)
            {
                // this is good, but we haven't played any dumpling yet
                score += 1;
            }
        }

        ////// --- NIGIRI + WASABI synergy
        int wasabi_played_count = wasabi_played_counter.getValue();
        int squid_played_count = squid_played_counter.getValue();
        int salmon_played_count = salmon_played_counter.getValue();
        int egg_played_count = egg_played_counter.getValue();

        if (wasabi_played_count > 0)
        {
            if (squid_in_hand > 0)
            {
                score += params.multiplierWasabi * params.valueSquidNigiri / 2.0;
            }
            else if (salmon_in_hand > 0)
            {
                score += params.multiplierWasabi * params.valueSalmonNigiri / 2.0;
            }
            else if (egg_in_hand > 0)
            {
                score += params.multiplierWasabi * params.valueEggNigiri / 2.0;
            }
            else
            {
                score -= 1; // wasted our wasabi card
            }
        }
        else
        {
            if ( wassabi_in_hand > 0 )
            {
                if(squid_in_hand > 0)
                {
                    score += 2; // we can potentially play one of the wasabi-nigiri combos; promising
                }
                else if(salmon_in_hand > 0)
                {
                    score += 1.5;
                }
                else if(egg_in_hand > 0)
                {
                    score += 1;
                }
            }
            else
            {
                if(squid_in_hand > 0)
                {
                    score += 1.5; // we can potentially play one of the wasabi-nigiri combos; promising
                }
                else if(salmon_in_hand > 0)
                {
                    score += 1;
                }
                else if(egg_in_hand > 0)
                {
                    score += 0.5;
                }

            }
        }

        return score;
    }

    /**
     * Return a fresh copy of this heuristic.
     *
     * @return - new heuristic object.
     */
    @Override
    protected SushiGoRuleBasedHeuristic _copy() {
        return new SushiGoRuleBasedHeuristic();
    }

    /**
     * Checks if the given object is the same as the current.
     *
     * @param o - other object to test equals for.
     * @return true if the two objects are equal, false otherwise
     */
    @Override
    protected boolean _equals(Object o) {
        return o instanceof SushiGoRuleBasedHeuristic;
    }

    /**
     * @return Returns Tuned Parameters corresponding to the current settings
     * (will use all defaults if setParameterValue has not been called at all)
     */
    @Override
    public SushiGoRuleBasedHeuristic instantiate() {
        return this._copy();
    }
}