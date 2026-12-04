package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType

fun TemplateType.spec(): TemplateSpec = when (this) {
    TemplateType.EVALBEE -> EvalBeeTemplate.spec
    TemplateType.ZIPGRADE -> ZipGradeTemplate.spec
}