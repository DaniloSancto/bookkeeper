package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord;
import dev.danilosantos.bookkeeper.statement.service.CategorySuggester;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CategorySuggesterTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Dl *Uberrides | DL UBERRIDES",
            "Dl*Uberrides | DL UBERRIDES",
            "Escola Fictícia - Parcela 3/12 | ESCOLA FICTICIA",
            "Dl*Musica P48d8 | DL MUSICA",
            "SEGURO FICTICIO- NOV/26 | SEGURO FICTICIO",
            "JUROS PERIODO: 26/08 A 25/09/26 | JUROS PERIODO A",
            "99 Food | 99 FOOD",
            "123 | 123"
    })
    void theKeyKeepsTheMerchantAndDropsWhatChangesEveryMonth(String description, String key) {
        assertThat(CategorySuggester.merchantKey(description)).isEqualTo(key);
    }

    @Test
    void textWithoutAMerchantHasNoKey() {
        assertThat(CategorySuggester.merchantKey(null)).isNull();
        assertThat(CategorySuggester.merchantKey(" *- ")).isNull();
        assertThat(CategorySuggester.merchantKey("A".repeat(400))).hasSize(255);
    }

    @Test
    void suggestsTheCategoryLastGivenToTheMerchant() {
        CategorySuggester suggester = new CategorySuggester(List.of(
                new CategorizedRecord("Mercado Exemplo", null, 1L),
                new CategorizedRecord("MERCADO EXEMPLO", null, 2L)));

        assertThat(suggester.suggest("Mercado Exemplo", null)).isEqualTo(2L);
        assertThat(suggester.suggest("Outra Loja", null)).isNull();
        assertThat(suggester.suggest(null, null)).isNull();
    }

    @Test
    void recognizesTheMerchantEvenAfterTheUserRenamedTheExpense() {
        CategorySuggester suggester = new CategorySuggester(List.of(
                new CategorizedRecord("Uber para o trabalho", "DL UBERRIDES", 5L)));

        assertThat(suggester.suggest("Dl *Uberrides", "Dl *Uberrides")).isEqualTo(5L);
    }

    @Test
    void fallsBackToTheCounterpartyButPrefersTheWholeDescription() {
        CategorySuggester suggester = new CategorySuggester(List.of(
                new CategorizedRecord("Assinatura Exemplo", null, 1L),
                new CategorizedRecord("IOF de \"Loja Exterior\"", null, 9L),
                new CategorizedRecord("Loja Exterior", null, 3L)));

        assertThat(suggester.suggest("IOF de \"Assinatura Exemplo\"", "Assinatura Exemplo")).isEqualTo(1L);
        assertThat(suggester.suggest("IOF de \"Loja Exterior\"", "Loja Exterior")).isEqualTo(9L);
    }
}
