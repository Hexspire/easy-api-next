package com.itangcent.easyapi.channel.docs

import com.google.gson.JsonParser
import com.itangcent.easyapi.core.export.GrpcMetadata
import com.itangcent.easyapi.core.export.GrpcStreamingType
import com.itangcent.easyapi.core.export.HttpMethod
import com.itangcent.easyapi.core.export.httpMetadata
import com.itangcent.easyapi.core.export.ApiEndpoint
import com.itangcent.easyapi.core.psi.model.FieldModel
import com.itangcent.easyapi.core.psi.model.ObjectModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsCatalogFormatterTest {

    @Test
    fun `formats http and grpc endpoints without psi fields`() {
        val user = ObjectModel.Object(
            mapOf(
                "id" to FieldModel(ObjectModel.single("long"), comment = "user id", required = true),
                "name" to FieldModel(ObjectModel.single("string"), comment = "display name"),
            ),
            ref = "com.example.User",
        )
        val http = ApiEndpoint(
            name = "Get user",
            folder = "User",
            description = "Load one user",
            className = "UserController",
            metadata = httpMetadata(
                path = "/users/{id}",
                method = HttpMethod.GET,
                responseBody = user,
                responseType = "User",
            ),
        ).also { it.setPathParam("id", null, "user id") }
        val grpc = ApiEndpoint(
            name = "Say hello",
            folder = "Greeter",
            className = "GreeterService",
            metadata = GrpcMetadata(
                path = "/demo.Greeter/SayHello",
                serviceName = "Greeter",
                methodName = "SayHello",
                packageName = "demo",
                streamingType = GrpcStreamingType.UNARY,
                responseBody = user,
                responseType = "HelloReply",
            ),
        )

        val json = DocsCatalogFormatter.format(
            endpoints = listOf(http, grpc),
            projectId = "demo",
            projectName = "Demo",
            publishedAt = "2026-12-28T00:00:00Z",
        )
        val root = JsonParser.parseString(json).asJsonObject
        assertEquals(1, root.get("schemaVersion").asInt)
        assertEquals("demo", root.getAsJsonObject("project").get("id").asString)
        assertEquals(2, root.getAsJsonArray("endpoints").size())

        val httpJson = root.getAsJsonArray("endpoints")[0].asJsonObject
        assertEquals("http:GET:/users/{id}", httpJson.get("id").asString)
        assertEquals("GET", httpJson.get("method").asString)
        assertEquals("path", httpJson.getAsJsonArray("parameters")[0].asJsonObject.get("in").asString)
        assertEquals("User", httpJson.getAsJsonObject("responseBody").get("typeName").asString)
        assertTrue(httpJson.getAsJsonObject("responseBody").getAsJsonArray("fields").size() >= 2)

        val grpcJson = root.getAsJsonArray("endpoints")[1].asJsonObject
        assertEquals("gRPC", grpcJson.get("protocol").asString)
        assertEquals("Greeter", grpcJson.getAsJsonObject("grpc").get("service").asString)
        assertEquals("UNARY", grpcJson.getAsJsonObject("grpc").get("streaming").asString)

        assertFalse(json.contains("sourceClass"))
        assertFalse(json.contains("sourceMethod"))
        assertFalse(json.contains("Psi"))
    }

    @Test
    fun `uses the path as the name when the endpoint has no name`() {
        val endpoint = ApiEndpoint(
            metadata = httpMetadata(path = "/health", method = HttpMethod.GET),
        )
        val json = DocsCatalogFormatter.format(listOf(endpoint), "demo", "Demo", "t")
        val name = JsonParser.parseString(json).asJsonObject
            .getAsJsonArray("endpoints")[0].asJsonObject
            .get("name").asString
        assertEquals("/health", name)
    }

    @Test
    fun `deduplicates endpoint ids`() {
        val endpoint = ApiEndpoint(
            name = "Ping",
            metadata = httpMetadata(path = "/ping", method = HttpMethod.GET),
        )
        val json = DocsCatalogFormatter.format(listOf(endpoint, endpoint), "demo", "Demo", "t")
        val endpoints = JsonParser.parseString(json).asJsonObject.getAsJsonArray("endpoints")
        assertEquals("http:GET:/ping", endpoints[0].asJsonObject.get("id").asString)
        assertEquals("http:GET:/ping#2", endpoints[1].asJsonObject.get("id").asString)
    }
}
