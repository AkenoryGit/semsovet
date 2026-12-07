package com.akenory.semsovet.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class NamesTest {
    @Test
    fun genitiveOfFamilyNames() {
        mapOf(
            "Паша" to "Паши", "Аня" to "Ани", "Нина" to "Нины", "Тёма" to "Тёмы", "Ольга" to "Ольги", "Саша" to "Саши",
            "Мария" to "Марии", "Илья" to "Ильи", "Андрей" to "Андрея", "Игорь" to "Игоря", "Иван" to "Ивана",
            "Пётр" to "Петра", "Павел" to "Павла", "Любовь" to "Любови", "бабушка Нина" to "бабушки Нины",
            "Тео" to "Тео", "Alex" to "Alex", "  Аня " to "Ани", "Я" to "Я",
        ).forEach { (name, genitive) -> assertEquals(genitive, Names.genitive(name), name) }
    }
}
