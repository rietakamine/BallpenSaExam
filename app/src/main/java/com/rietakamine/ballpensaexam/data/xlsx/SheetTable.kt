package com.rietakamine.ballpensaexam.data.xlsx

/** One tab of a workbook: its name and its rows of text cells (short rows are not padded). */
class SheetTable(val name: String, val rows: List<List<String>>)
