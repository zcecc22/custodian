package xyz.frentzel.custodian.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.database.element.DateInstant
import xyz.frentzel.custodian.database.element.icon.IconImage
import xyz.frentzel.custodian.model.DataDate
import xyz.frentzel.custodian.model.DataTime
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Abstract ViewModel for node editing common properties (icon, date).
 */
abstract class NodeEditViewModel : ViewModel() {

    private val _nodeEditEvents = MutableSharedFlow<NodeEditEvent>(replay = 0)
    val nodeEditEvents: SharedFlow<NodeEditEvent> = _nodeEditEvents.asSharedFlow()


    fun requestIconSelection(oldIconImage: IconImage) {
        viewModelScope.launch {
            _nodeEditEvents.emit(NodeEditEvent.RequestIconSelection(oldIconImage))
        }
    }

    fun selectIcon(iconImage: IconImage) {
        viewModelScope.launch {
            _nodeEditEvents.emit(NodeEditEvent.OnIconSelected(iconImage))
        }
    }

    fun requestDateTimeSelection(dateInstant: DateInstant) {
        viewModelScope.launch {
            _nodeEditEvents.emit(NodeEditEvent.RequestDateTimeSelection(dateInstant))
        }
    }

    fun selectDate(date: DataDate) {
        viewModelScope.launch {
            _nodeEditEvents.emit(NodeEditEvent.OnDateSelected(date))
        }
    }

    fun selectTime(dataTime: DataTime) {
        viewModelScope.launch {
            _nodeEditEvents.emit(NodeEditEvent.OnTimeSelected(dataTime))
        }
    }

    sealed class NodeEditEvent {
        data class RequestIconSelection(
            val icon: IconImage,
        ) : NodeEditEvent()

        data class OnIconSelected(
            val icon: IconImage
        ) : NodeEditEvent()

        data class RequestDateTimeSelection(
            val dateInstant: DateInstant
        ) : NodeEditEvent()

        data class OnDateSelected(
            val date: DataDate
        ) : NodeEditEvent()

        data class OnTimeSelected(
            val time: DataTime
        ) : NodeEditEvent()
    }
}