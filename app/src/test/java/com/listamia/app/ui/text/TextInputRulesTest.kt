package com.listamia.app.ui.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextInputRulesTest {
    @Test fun uppercasesFirstLetterOnly() {
        assertEquals("Купить продукты", TextInputRules.capitalizeFirstLetter("купить продукты"))
        assertEquals("  Привет, мир", TextInputRules.capitalizeFirstLetter("  привет, мир"))
        assertEquals("Проверить HTTP", TextInputRules.capitalizeFirstLetter("проверить HTTP"))
    }

    @Test fun acceptsPastedMultilineTextWithoutChangingOtherLines() {
        assertEquals("Список\nвторая строка", TextInputRules.capitalizeFirstLetter("список\nвторая строка"))
    }

    @Test fun preservesLinksAndEmailAddresses() {
        assertEquals("https://example.com/Path", TextInputRules.capitalizeFirstLetter("https://example.com/Path"))
        assertEquals("name@example.com", TextInputRules.capitalizeFirstLetter("name@example.com"))
    }

    @Test fun preservesDigitsSymbolsAndAlreadyCapitalizedText() {
        assertEquals("123", TextInputRules.capitalizeFirstLetter("123"))
        assertEquals("«Задача»", TextInputRules.capitalizeFirstLetter("«Задача»"))
        assertEquals("№ 5 Задача", TextInputRules.capitalizeFirstLetter("№ 5 задача"))
    }
}
