package com.burgerpizzahouse.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class OrderDraftTest {

    @Test
    void sameProductWithDifferentDetailsKeepsSeparateLines() {
        OrderDraft draft = new OrderDraft();
        draft.add(1);
        draft.add(1);
        assertEquals(1, draft.getLines().size());

        draft.split(draft.getLines().get(0).getId());
        draft.getLines().get(1).setOtherFlavors(List.of(2L));
        assertEquals(2, draft.getLines().size());

        draft.add(1); // soma na linha sem detalhes
        assertEquals(2, draft.getLines().get(0).getQuantity());
        assertEquals(1, draft.getLines().get(1).getQuantity());
    }

    @Test
    void acceptsUpToThreeOtherFlavorsWithoutRepeats() {
        OrderDraft draft = new OrderDraft();
        draft.add(1);
        draft.getLines().get(0).setOtherFlavors(List.of(1L, 2L, 2L, 3L, 4L, 5L));
        assertEquals(List.of(2L, 3L, 4L), draft.getLines().get(0).getOtherFlavors());
    }
}
