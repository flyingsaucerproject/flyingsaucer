package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SelectorTest {
    @Test
    void assignsUniqueIdToEverySelector() {
        Selector s1 = new Selector(mock());
        Selector s2 = new Selector(mock());

        assertThat(s2.getSelectorID()).isNotEqualTo(s1.getSelectorID());
    }

    @Test
    void orderOfEmptySelectorIsAllZeros() {
        assertThat(selector(0, 0, 0, 0).getOrder()).isEqualTo("000000000000000");
    }

    @Test
    void orderConsistsOfZeroPaddedSpecificityAndPosition() {
        assertThat(selector(1, 22, 333, 4444).getOrder())
            .isEqualTo("0" + "001" + "022" + "333" + "04444");
    }

    @Test
    void orderTakesOnlyLastThreeDigitsOfOverflowingValues() {
        assertThat(selector(1234, 5678, 9012, 123456).getOrder())
            .isEqualTo("0" + "234" + "678" + "012" + "23456");
    }

    @ParameterizedTest
    @CsvSource({
        "0, 0, 0, 0",
        "1, 1, 1, 1",
        "9, 99, 999, 9999",
        "10, 100, 1000, 10000",
        "999, 999, 999, 99999",
        "1000, 1000, 1000, 100000",
        "123456, 654321, 111111, 7654321",
        "2147483647, 2147483647, 2147483647, 2147483647"
    })
    void orderHasFixedLengthAndOnlyDigits(int b, int c, int d, int pos) {
        assertThat(selector(b, c, d, pos).getOrder())
            .hasSize(15)
            .containsOnlyDigits();
    }

    @Test
    void orderIsTakenFromDeepestChainedSelector() {
        Selector outer = selector(0, 0, 1, 0);
        Selector inner = selector(0, 2, 0, 0);
        outer.setChainedSelector(inner);
        outer.setPos(5);

        assertThat(outer.getOrder()).isEqualTo(inner.getOrder()).isEqualTo("0" + "000" + "002" + "000" + "00005");
    }

    @Test
    void orderIsSortableBySpecificityThenPosition() {
        Selector low = selector(0, 0, 9, 99);
        Selector high = selector(0, 1, 0, 1);
        Selector highLater = selector(0, 1, 0, 2);

        assertThat(low.getOrder()).isLessThan(high.getOrder());
        assertThat(high.getOrder()).isLessThan(highLater.getOrder());
    }

    private static Selector selector(int b, int c, int d, int pos) {
        Selector selector = new Selector(mock());
        selector.setSpecificityB(b);
        selector.setSpecificityC(c);
        selector.setSpecificityD(d);
        selector.setPos(pos);
        return selector;
    }
}
