package com.myadidi.universalai.connector.contract.testing

import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.contractSemanticExceptionOrNull
import kotlin.test.*

class ContentContractFixtureTests {
    @Test
    fun authoritativeTypedContentCorpusHasEquivalentProductionSemanticsOnEveryHost() {
        ContentContractFixtures.all.forEach { fixture ->
            if (fixture.layer == null) {
                val request = UniversalAiContentRequest.fromJson(fixture.source)
                assertEquals(request, UniversalAiContentRequest.fromJson(request.toJson()), fixture.id)
            } else {
                val failure = assertFailsWith<Exception>(fixture.id) { UniversalAiContentRequest.fromJson(fixture.source) }
                if (fixture.layer == "semantic") {
                    assertEquals(fixture.code, failure.contractSemanticExceptionOrNull()?.code, fixture.id)
                    assertEquals(fixture.expectedPath, failure.contractSemanticExceptionOrNull()?.path, fixture.id)
                }
            }
        }
    }
}
