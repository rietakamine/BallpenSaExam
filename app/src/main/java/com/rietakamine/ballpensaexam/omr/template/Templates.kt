package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType

fun TemplateType.spec(): TemplateSpec = when (this) {
    TemplateType.EVALBEE -> EvalBeeTemplate.spec
    TemplateType.ZIPGRADE -> ZipGradeTemplate.spec
    // Custom sheets depend on the exam's settings: build CustomSheetLayout(params).spec instead.
    TemplateType.CUSTOM -> error("CUSTOM has no fixed spec; use CustomSheetLayout(params).spec")
}