package games.sushigo;

import core.AbstractGameState;
import core.components.Deck;
import core.interfaces.IStateHeuristic;
import evaluation.optimisation.TunableParameters;
import games.sushigo.cards.SGCard;

import java.util.*;

/**
 * Probabilistic Sushi Go state evaluation.
 *
 * Adds to the current score the expected value of set bonuses (Sashimi, Tempura, Wasabi + Nigiri,
 * Dumplings, Maki, Pudding). Hands are passed in a known order, so the hands we will see next are known
 * cards; the chance of drawing a card type from each is a hypergeometric probability, and the chance of
 * completing a set across several picks is a Poisson-binomial tail. Designed for 3 players.
 */
public class SushiGoProbabilisticHeuristic extends TunableParameters implements IStateHeuristic {

    public SushiGoProbabilisticHeuristic() {}

    @Override
    public void _reset() {}

    @Override
    public double evaluateState(AbstractGameState gs, int playerId) {
        SGGameState state = (SGGameState) gs;
        SGParameters params = (SGParameters) state.getGameParameters();

        double baseScore = state.getGameScore(playerId);

        List<Deck<SGCard>> hands = state.getPlayerHands();
        int myHandSize = hands.get(playerId).getSize();
        if (myHandSize < 2 || myHandSize > 7) return baseScore;

        // --- Expected values per card family ---
        double expectedSashimi = expectedSashimiValue(state, playerId);
        double expectedTempura = expectedTempuraValue(state, playerId);
        double expectedWasabi  = expectedWasabiValue(state, playerId);
        double expectedDumpling = expectedDumplingValue(state, playerId);
        double expectedMaki     = expectedMakiValue(state, playerId);
        double expectedPudding  = expectedPuddingValue(state, playerId);

        // --- Weighted combination ---
        return baseScore
                + 0.7 * expectedSashimi
                + expectedTempura
                + expectedWasabi * (params.multiplierWasabi - 1)
                + 0.5 * expectedDumpling
                + 0.3 * expectedMaki
                + 0.2 * expectedPudding;
    }

    // ======================================================================
    // ===============  S A S H I M I   (3 -> 10 pts)  ======================
    // ======================================================================
    private double expectedSashimiValue(SGGameState state, int playerID) {
        double baseScore = state.getGameScore(playerID);
        List<Deck<SGCard>> hands = state.getPlayerHands();
        int myHandSize = hands.get(playerID).getSize();
        if (myHandSize < 2 || myHandSize > 7) return 0.0;

        Map<SGCard.SGCardType, core.components.Counter>[] playedByType = state.getPlayedCardTypes();
        int mySashimi = playedByType[playerID].get(SGCard.SGCardType.Sashimi).getValue();

        int remainder = mySashimi % 3;
        int needed = (remainder == 0 ? 3 : 3 - remainder);
        int opportunities = myHandSize - 1;
        if (needed > opportunities) return 0.0;

        int nPlayers = state.getNPlayers();
        List<Deck<SGCard>> futureHandsNow = new ArrayList<>();
        for (int step = 1; step <= opportunities; step++) {
            int owner = (playerID + step) % nPlayers;
            futureHandsNow.add(hands.get(owner));
        }

        List<Double> p = new ArrayList<>();
        for (int step = 1; step <= opportunities; step++) {
            Deck<SGCard> H = futureHandsNow.get(step - 1);
            int N = H.getSize();
            if (N <= 0) { p.add(0.0); continue; }

            int K = 0;
            for (SGCard c : H.getComponents())
                if (c.type == SGCard.SGCardType.Sashimi) K++;

            int r = step;
            int n = Math.max(0, N - r);

            double pj = 0.0;
            if (n > 0 && N > 0 && K > 0)
                pj = 1.0 - hypergeomNoHit(N, K, n);
            p.add(clamp01(pj));
        }

        double pCombo = probabilityAtLeastK(p, needed);
        int comboValue = ((SGParameters) state.getGameParameters()).valueSashimiTriple;
        return pCombo * comboValue;
    }

    // ======================================================================
    // ================  T E M P U R A   (2 -> 5 pts)  ======================
    // ======================================================================
    private double expectedTempuraValue(SGGameState state, int playerId) {
        int myTempura = state.getPlayedCardTypes(SGCard.SGCardType.Tempura, playerId).getValue();
        int remainder = myTempura % 2;
        int needed = (remainder == 0 ? 2 : 1);
        if (needed == 0) return 0.0;

        List<Deck<SGCard>> futureHands = estimateFutureHands(state, playerId);
        double[] p = new double[futureHands.size()];
        for (int j = 0; j < futureHands.size(); j++) {
            Deck<SGCard> hand = futureHands.get(j);
            int k = 0;
            for (SGCard c : hand.getComponents())
                if (c.type == SGCard.SGCardType.Tempura) k++;
            int N = hand.getSize();
            int n = Math.max(0, N - 1);
            p[j] = (N > 0 && k > 0 && n > 0) ? 1.0 - hypergeometricPMF(0, N, k, n) : 0.0;
            p[j] = clamp01(p[j]);
        }

        double pAtLeastNeeded = poissonBinomialAtLeast(p, needed);
        return pAtLeastNeeded * 5.0;
    }

    // ======================================================================
    // ==============  W A S A B I   +   N I G I R I  ======================
    // ======================================================================
    private double expectedWasabiValue(SGGameState state, int playerId) {
        int nWasabi = state.getPlayedCardTypes(SGCard.SGCardType.Wasabi, playerId).getValue();
        if (nWasabi <= 0) return 0.0;

        SGParameters params = (SGParameters) state.getGameParameters();
        List<Deck<SGCard>> futureHands = estimateFutureHands(state, playerId);
        double[] pEgg = new double[futureHands.size()];
        double[] pSalmon = new double[futureHands.size()];
        double[] pSquid = new double[futureHands.size()];

        for (int j = 0; j < futureHands.size(); j++) {
            Deck<SGCard> hand = futureHands.get(j);
            int N = hand.getSize();
            int egg = 0, salmon = 0, squid = 0;
            for (SGCard c : hand.getComponents()) {
                if (c.type == SGCard.SGCardType.EggNigiri) egg++;
                else if (c.type == SGCard.SGCardType.SalmonNigiri) salmon++;
                else if (c.type == SGCard.SGCardType.SquidNigiri) squid++;
            }
            int n = Math.max(0, N - 1);
            pEgg[j]    = (N > 0 && egg    > 0 && n > 0) ? 1.0 - hypergeometricPMF(0, N, egg, n) : 0.0;
            pSalmon[j] = (N > 0 && salmon > 0 && n > 0) ? 1.0 - hypergeometricPMF(0, N, salmon, n) : 0.0;
            pSquid[j]  = (N > 0 && squid  > 0 && n > 0) ? 1.0 - hypergeometricPMF(0, N, squid, n) : 0.0;
            pEgg[j] = clamp01(pEgg[j]); pSalmon[j] = clamp01(pSalmon[j]); pSquid[j] = clamp01(pSquid[j]);
        }

        double P_Egg = poissonBinomialAtLeast(pEgg, 1);
        double P_Salmon = poissonBinomialAtLeast(pSalmon, 1);
        double P_Squid = poissonBinomialAtLeast(pSquid, 1);

        double expectedNigiriValue =
                (params.valueEggNigiri * P_Egg +
                        params.valueSalmonNigiri * P_Salmon +
                        params.valueSquidNigiri * P_Squid) / 3.0;

        return nWasabi * expectedNigiriValue;
    }

    // ======================================================================
    // ===================  D U M P L I N G S   =============================
    // ======================================================================
    private double expectedDumplingValue(SGGameState state, int playerId) {
        int myDumplings = state.getPlayedCardTypes(SGCard.SGCardType.Dumpling, playerId).getValue();
        if (myDumplings >= 5) return 0.0;

        List<Deck<SGCard>> futureHands = estimateFutureHands(state, playerId);
        double[] p = new double[futureHands.size()];
        for (int j = 0; j < futureHands.size(); j++) {
            Deck<SGCard> hand = futureHands.get(j);
            int N = hand.getSize();
            int k = 0;
            for (SGCard c : hand.getComponents())
                if (c.type == SGCard.SGCardType.Dumpling) k++;
            int n = Math.max(0, N - 1);
            p[j] = (N > 0 && k > 0 && n > 0) ? 1.0 - hypergeometricPMF(0, N, k, n) : 0.0;
            p[j] = clamp01(p[j]);
        }

        int[] dumplingScores = {0, 1, 3, 6, 10, 15};
        double EV = 0.0;
        for (int extra = 1; extra <= 5 - myDumplings; extra++) {
            double prob = poissonBinomialAtLeast(p, extra);
            int newScore = dumplingScores[Math.min(myDumplings + extra, 5)];
            int oldScore = dumplingScores[myDumplings];
            EV += prob * (newScore - oldScore);
        }
        return EV;
    }

    // ======================================================================
    // =====================  M A K I   R O L L S  ==========================
    // ======================================================================
    private double expectedMakiValue(SGGameState state, int playerId) {
        // Maki roll icons we already have (the state's Maki counter)
        int myMaki = state.getPlayedCardTypes(SGCard.SGCardType.Maki, playerId).getValue();
        int nPlayers = state.getNPlayers();

        // average of the other players
        double avgOthers = 0.0;
        for (int i = 0; i < nPlayers; i++) {
            if (i == playerId) continue;
            avgOthers += state.getPlayedCardTypes(SGCard.SGCardType.Maki, i).getValue();
        }
        avgOthers /= (nPlayers - 1);

        double diff = myMaki - avgOthers;

        // rough estimate of the chance of adding Maki from the hands still to come
        List<Deck<SGCard>> futureHands = estimateFutureHands(state, playerId);
        double makiGainProb = 0.0;
        for (Deck<SGCard> hand : futureHands) {
            int rolls = 0;
            for (SGCard c : hand.getComponents()) {
                if (c.type == SGCard.SGCardType.Maki) rolls += c.count;  // each Maki card carries 1 to 3 roll icons
            }
            if (rolls > 0) makiGainProb += 0.2;  // simplified probability
        }
        makiGainProb = clamp01(makiGainProb);

        // proxy EV for first / second place in Maki (6 / 3 points, split on ties)
        double EV;
        if (diff >= 2) {
            EV = 6.0 * 0.9;                        // probably first
        } else if (diff >= 0) {
            EV = 6.0 * 0.5 + 3.0 * 0.3;            // borderline first / second
        } else {
            EV = makiGainProb * 3.0;               // chance of reaching second place
        }

        return EV * 0.5; // scaled down so Maki does not dominate the heuristic
    }


    // ======================================================================
    // =======================  P U D D I N G S  ============================
    // ======================================================================
    private double expectedPuddingValue(SGGameState state, int playerId) {
        int nPlayers = state.getNPlayers();
        int myPudding = state.getPlayedCardTypes(SGCard.SGCardType.Pudding, playerId).getValue();

        double avgOthers = 0.0;
        for (int i = 0; i < nPlayers; i++) {
            if (i == playerId) continue;
            avgOthers += state.getPlayedCardTypes(SGCard.SGCardType.Pudding, i).getValue();
        }
        avgOthers /= (nPlayers - 1);

        double diff = myPudding - avgOthers;
        return diff * 2.0;
    }

    // ======================================================================
    // ====================  H E L P E R S  ==========================
    // ======================================================================
    private List<Deck<SGCard>> estimateFutureHands(SGGameState state, int playerId) {
        List<Deck<SGCard>> hands = state.getPlayerHands();
        int nPlayers = state.getNPlayers();
        int myHandSize = hands.get(playerId).getSize();
        int opportunities = myHandSize - 1;
        List<Deck<SGCard>> future = new ArrayList<>();
        for (int step = 1; step <= opportunities; step++) {
            int owner = (playerId + step) % nPlayers;
            future.add(hands.get(owner));
        }
        return future;
    }

    private double hypergeomNoHit(int N, int K, int n) {
        if (n < 0 || n > N) return 0.0;
        double num = combination(N - K, n);
        double den = combination(N, n);
        if (den == 0.0) return 0.0;
        return clamp01(num / den);
    }

    private double hypergeometricPMF(int x, int N, int K, int n) {
        if (x < 0 || x > K || x > n || n > N) return 0.0;
        double num = combination(K, x) * combination(N - K, n - x);
        double den = combination(N, n);
        if (den == 0.0) return 0.0;
        return clamp01(num / den);
    }

    private double probabilityAtLeastK(List<Double> p, int k) {
        int m = p.size();
        if (k <= 0) return 1.0;
        if (k > m) return 0.0;

        double[] dp = new double[m + 1];
        dp[0] = 1.0;

        for (double pj : p) {
            double[] next = new double[m + 1];
            for (int s = 0; s <= m; s++) {
                next[s] += dp[s] * (1.0 - pj);
                if (s + 1 <= m) next[s + 1] += dp[s] * pj;
            }
            dp = next;
        }

        double sum = 0.0;
        for (int s = k; s <= m; s++) sum += dp[s];
        return clamp01(sum);
    }

    private double poissonBinomialAtLeast(double[] p, int k) {
        int m = p.length;
        if (k <= 0) return 1.0;
        if (k > m) return 0.0;

        double[] dp = new double[m + 1];
        dp[0] = 1.0;

        for (double pj : p) {
            double[] next = new double[m + 1];
            for (int s = 0; s <= m; s++) {
                next[s] += dp[s] * (1.0 - pj);
                if (s + 1 <= m) next[s + 1] += dp[s] * pj;
            }
            dp = next;
        }

        double sum = 0.0;
        for (int s = k; s <= m; s++) sum += dp[s];
        return clamp01(sum);
    }

    private double combination(int n, int k) {
        if (k < 0 || k > n) return 0.0;
        if (k == 0 || k == n) return 1.0;
        k = Math.min(k, n - k);
        double res = 1.0;
        for (int i = 1; i <= k; i++) {
            res = res * (n - i + 1) / i;
        }
        return res;
    }

    private double clamp01(double x) {
        return Math.max(0.0, Math.min(1.0, x));
    }

    @Override
    protected SushiGoProbabilisticHeuristic _copy() { return new SushiGoProbabilisticHeuristic(); }

    @Override
    protected boolean _equals(Object o) { return o instanceof SushiGoProbabilisticHeuristic; }

    @Override
    public SushiGoProbabilisticHeuristic instantiate() { return this._copy(); }
}
