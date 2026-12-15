package com.giathinh.uthconnect.domain.model

class StudentAssistantError(val failure: StudentAssistantFailure) : IllegalStateException()
