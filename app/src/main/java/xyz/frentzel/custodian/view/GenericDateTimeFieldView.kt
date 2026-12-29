package xyz.frentzel.custodian.view

import xyz.frentzel.custodian.database.element.DateInstant

interface GenericDateTimeFieldView: GenericFieldView {
    var activation: Boolean
    var dateTime: DateInstant
}