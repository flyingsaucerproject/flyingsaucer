package org.xhtmlrenderer.css.newmatch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SelectorTest {
    @Test
    void assignsUniqueIdToEverySelector() {
        Selector s1 = new Selector(mock());
        Selector s2 = new Selector(mock());

        assertThat(s2.getSelectorID()).isNotEqualTo(s1.getSelectorID() + 1);
        assertThat(s2.getSelectorID()).isNotEqualTo(s1.getSelectorID());
    }
}