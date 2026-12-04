package com.rietakamine.ballpensaexam.ui.common

import com.rietakamine.ballpensaexam.domain.model.TemplateType

/** Name shown for a sheet type. The flexible sheet is called BSE. */
fun TemplateType.sheetName(): String = if (this == TemplateType.CUSTOM) "BSE" else displayName
