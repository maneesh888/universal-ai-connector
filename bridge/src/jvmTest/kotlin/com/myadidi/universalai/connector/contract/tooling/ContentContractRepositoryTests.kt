package com.myadidi.universalai.connector.contract.tooling

import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.testing.ContentContractFixtures
import com.networknt.schema.InputFormat
import com.networknt.schema.SchemaLocation
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import com.networknt.schema.dialect.Dialects
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.*
import kotlinx.serialization.json.*

class ContentContractRepositoryTests {
    private val root = Path.of(checkNotNull(System.getProperty("uac.contracts.root")))
    private val json = Json
    private val schemaId = "urn:universal-ai-connector:contract:v2:content-request"

    @Test
    fun v2SchemaManifestAndMultiplatformMirrorHaveZeroDrift() {
        val documents = Files.walk(root.resolve("schemas")).use { paths ->
            paths.filter { it.toString().endsWith(".schema.json") }.map { path ->
                val source = path.readText()
                json.parseToJsonElement(source).jsonObject.getValue("\$id").jsonPrimitive.content to source
            }.toList()
        }
        assertEquals(documents.size, documents.map { it.first }.toSet().size)
        val schemas = documents.toMap()
        val source = schemas.getValue(schemaId)
        val meta = SchemaRegistry.withDialect(Dialects.getDraft202012()).getSchema(SchemaLocation.of(Dialects.getDraft202012().id))
        assertTrue(meta.validate(source, InputFormat.JSON).isEmpty(), "Typed schema is not meta-valid")
        assertGoverned(json.parseToJsonElement(source), schemas.keys)
        val registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12) { it.schemas(schemas) }
        val schema = registry.getSchema(SchemaLocation.of(schemaId))
        val manifest = json.parseToJsonElement(root.resolve("content-fixture-manifest.json").readText()).jsonObject
        assertEquals("1", manifest.getValue("manifestVersion").jsonPrimitive.content)
        assertEquals("2", manifest.getValue("contractVersion").jsonPrimitive.content)
        assertEquals(schemaId, manifest.getValue("schemaId").jsonPrimitive.content)
        val fixtures = manifest.getValue("fixtures").jsonArray.map { it.jsonObject }
        val mirrored = ContentContractFixtures.all
        assertEquals(fixtures.map { it.getValue("id").jsonPrimitive.content }, mirrored.map { it.id })
        assertEquals(fixtures.size, mirrored.map { it.path }.toSet().size)
        val trackedPaths = Files.walk(root.resolve("fixtures/v2")).use { paths ->
            paths.filter { it.toString().endsWith(".json") }.map { root.parent.relativize(it).toString().replace('\\', '/') }.toList().toSet()
        }
        assertEquals(trackedPaths, mirrored.map { it.path }.toSet())
        assertTrue(mirrored.any { it.layer == null }, "Direct valid schema coverage is required")
        val mismatches = linkedMapOf<String, JsonElement>()
        fixtures.zip(mirrored).forEach { (record, fixture) ->
            assertEquals(record, json.parseToJsonElement(fixture.metadata), fixture.id)
            assertEquals(fixture.path, record.getValue("path").jsonPrimitive.content)
            assertEquals(fixture.layer, record["expectedLayer"]?.jsonPrimitive?.contentOrNull)
            assertEquals(fixture.code, record["expectedCode"]?.jsonPrimitive?.contentOrNull)
            assertTrue(fixture.path.startsWith("contracts/fixtures/v2/") && ".." !in fixture.path)
            assertTrue(Files.readAllBytes(root.parent.resolve(fixture.path)).contentEquals(fixture.source.encodeToByteArray()), fixture.id)
            val errors = schema.validate(fixture.source, InputFormat.JSON)
            if (fixture.layer == "schema") {
                assertTrue(errors.isNotEmpty(), "${fixture.id}: expected schema rejection")
                val signature = JsonArray(errors.map { error -> buildJsonObject {
                    put("keyword", error.keyword)
                    put("path", error.instanceLocation.toString())
                } }.distinct().sortedBy { it.toString() })
                if (signature != record["expectedSchemaErrors"]) mismatches[fixture.id] = signature
            } else {
                assertTrue(errors.isEmpty(), "${fixture.id}: schema errors: $errors")
                if (fixture.layer == null) {
                    val encoded = UniversalAiContentRequest.fromJson(fixture.source).toJson()
                    assertTrue(schema.validate(encoded, InputFormat.JSON).isEmpty(), "${fixture.id}: production encoding drift")
                }
            }
        }
        assertTrue(mismatches.isEmpty(), "CONTENT_SCHEMA_SIGNATURES " + JsonObject(mismatches).toString())
    }

    private fun assertGoverned(schema: JsonElement, ids: Set<String>) {
        if (schema is JsonPrimitive && schema.booleanOrNull != null) return
        val fields = schema.jsonObject
        val keywords = setOf("\$schema", "\$id", "title", "description", "type", "properties", "required", "additionalProperties",
            "\$ref", "const", "enum", "pattern", "minLength", "maxLength", "minItems", "maxItems", "items", "minimum", "maximum", "not", "anyOf", "oneOf", "allOf")
        assertTrue(fields.keys.all { it in keywords }, "Ungoverned typed schema keyword")
        fields["\$ref"]?.let { assertTrue(it.jsonPrimitive.content in ids, "Unresolved/external typed schema reference") }
        fields["properties"]?.jsonObject?.values?.forEach { assertGoverned(it, ids) }
        listOf("items", "additionalProperties", "not").forEach { name -> fields[name]?.let { assertGoverned(it, ids) } }
        listOf("allOf", "anyOf", "oneOf").forEach { name -> fields[name]?.jsonArray?.forEach { assertGoverned(it, ids) } }
    }
}
