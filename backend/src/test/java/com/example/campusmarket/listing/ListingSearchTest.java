package com.example.campusmarket.listing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ListingSearchTest {
    @Test
    void splitsOnWhitespaceLowercasesAndDropsRepeats() {
        assertThat(ListingSearch.words("  Red   BIKE red ")).containsExactly("red", "bike");
        assertThat(ListingSearch.words(null)).isEmpty();
        assertThat(ListingSearch.words("   ")).isEmpty();
        assertThat(ListingSearch.words("a b c d e f g h i j")).hasSize(8);
        assertThat(ListingSearch.words("de\0sk")).containsExactly("desk");
    }

    @Test
    void escapesLikeWildcards() {
        assertThat(ListingSearch.escapeLike("50%_\\")).isEqualTo("50\\%\\_\\\\");
    }
}
