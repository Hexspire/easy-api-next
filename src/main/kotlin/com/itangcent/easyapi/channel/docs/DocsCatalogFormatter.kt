package com.itangcent.easyapi.channel.docs

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.itangcent.easyapi.core.export.ApiEndpoint
import com.itangcent.easyapi.core.export.GrpcMetadata
import com.itangcent.easyapi.core.export.HttpMetadata
import com.itangcent.easyapi.core.export.ParameterBinding
import com.itangcent.easyapi.core.export.path
import com.itangcent.easyapi.core.psi.model.FieldModel
import com.itangcent.easyapi.core.psi.model.ObjectModel
import com.itangcent.easyapi.format.spi.toJson
import java.time.Instant

/**
 * Converts scanned [ApiEndpoint]s into the schemaVersion 1 catalog the docs
 * portal stores. The output contains no PSI and no source paths.
 */
object DocsCatalogFormatter {

    const val SCHEMA_VERSION = 1

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    fun format(
        endpoints: List<ApiEndpoint>,
        projectId: String,
        projectName: String,
        publishedAt: String = Instant.now().toString(),
        description: String? = null,
    ): String {
        val root = JsonObject()
        root.addProperty("schemaVersion", SCHEMA_VERSION)
        root.add("project", JsonObject().apply {
            addProperty("id", projectId)
            addProperty("name", projectName)
            add("description", description?.let { com.google.gson.JsonPrimitive(it) } ?: JsonNull.INSTANCE)
            addProperty("publishedAt", publishedAt)
        })
        val array = JsonArray()
        val usedIds = mutableSetOf<String>()
        endpoints.forEach { endpoint ->
            array.add(endpointJson(endpoint, usedIds))
        }
        root.add("endpoints", array)
        return gson.toJson(root)
    }

    private fun endpointJson(endpoint: ApiEndpoint, usedIds: MutableSet<String>): JsonObject {
        val json = JsonObject()
        json.addProperty("id", uniqueId(baseId(endpoint), usedIds))
        json.addProperty("name", endpoint.name ?: endpoint.path)
        json.addProperty("folder", endpoint.folder ?: endpoint.className)
        json.add("description", endpoint.description.jsonOrNull())
        json.add("className", endpoint.className.jsonOrNull())
        when (val metadata = endpoint.metadata) {
            is HttpMetadata -> writeHttp(json, metadata)
            is GrpcMetadata -> writeGrpc(json, metadata)
        }
        return json
    }

    private fun writeHttp(json: JsonObject, metadata: HttpMetadata) {
        json.addProperty("protocol", "HTTP")
        json.addProperty("method", metadata.method.name)
        json.addProperty("path", metadata.path)
        json.add("contentType", metadata.contentType.jsonOrNull())
        val parameters = JsonArray()
        metadata.parameters
            .filter { it.binding !is ParameterBinding.Ignored }
            .forEach { param ->
                parameters.add(JsonObject().apply {
                    addProperty("name", param.name)
                    addProperty("in", bindingName(param.binding))
                    addProperty("type", param.type.rawType())
                    addProperty("required", param.required)
                    add("description", param.description.jsonOrNull())
                    add("example", param.example.jsonOrNull())
                })
            }
        json.add("parameters", parameters)
        val headers = JsonArray()
        metadata.headers.forEach { header ->
            headers.add(JsonObject().apply {
                addProperty("name", header.name)
                add("value", header.value.jsonOrNull())
                addProperty("required", header.required)
                add("description", header.description.jsonOrNull())
            })
        }
        json.add("headers", headers)
        json.add("requestBody", bodyJson(metadata.body))
        json.add("responseBody", bodyJson(metadata.responseBody, metadata.responseType))
        json.add("grpc", JsonNull.INSTANCE)
    }

    private fun writeGrpc(json: JsonObject, metadata: GrpcMetadata) {
        json.addProperty("protocol", "gRPC")
        json.addProperty("method", metadata.streamingType.name)
        json.addProperty("path", metadata.path)
        json.add("contentType", JsonNull.INSTANCE)
        json.add("parameters", JsonArray())
        json.add("headers", JsonArray())
        json.add("requestBody", bodyJson(metadata.body))
        json.add("responseBody", bodyJson(metadata.responseBody, metadata.responseType))
        json.add("grpc", JsonObject().apply {
            addProperty("service", metadata.serviceName)
            addProperty("method", metadata.methodName)
            addProperty("packageName", metadata.packageName)
            addProperty("streaming", metadata.streamingType.name)
            add("protoFile", metadata.protoFile.jsonOrNull())
        })
    }

    private fun bodyJson(model: ObjectModel?, typeName: String? = null): JsonElement {
        if (model == null) return JsonNull.INSTANCE
        val json = JsonObject()
        json.addProperty("typeName", typeName ?: typeLabel(model))
        json.add("example", parseJson(model.toJson()))
        val fields = JsonArray()
        collectFields(model, depth = 0, visited = mutableSetOf(), out = fields)
        json.add("fields", fields)
        return json
    }

    private fun collectFields(
        model: ObjectModel,
        depth: Int,
        visited: MutableSet<Int>,
        out: JsonArray,
    ) {
        if (depth > 6 || out.size() >= 512) return
        when (model) {
            is ObjectModel.Object -> {
                if (!visited.add(model.id)) return
                try {
                    model.fields.forEach { (name, field) ->
                        out.add(fieldJson(name, field, depth))
                        childModel(field.model)?.let { collectFields(it, depth + 1, visited, out) }
                    }
                } finally {
                    visited.remove(model.id)
                }
            }
            is ObjectModel.Array -> collectFields(model.item, depth, visited, out)
            is ObjectModel.MapModel -> collectFields(model.valueType, depth, visited, out)
            is ObjectModel.Single -> Unit
        }
    }

    private fun fieldJson(name: String, field: FieldModel, depth: Int): JsonObject =
        JsonObject().apply {
            addProperty("name", name)
            addProperty("type", typeLabel(field.model))
            addProperty("required", field.required)
            add("description", field.comment.jsonOrNull())
            addProperty("depth", depth)
        }

    private fun childModel(model: ObjectModel): ObjectModel? = when (model) {
        is ObjectModel.Object -> model
        is ObjectModel.Array -> model.item
        is ObjectModel.MapModel -> model.valueType
        is ObjectModel.Single -> null
    }

    private fun typeLabel(model: ObjectModel): String = when (model) {
        is ObjectModel.Single -> model.type
        is ObjectModel.Object -> simpleName(model.ref) ?: "object"
        is ObjectModel.Array -> typeLabel(model.item) + "[]"
        is ObjectModel.MapModel -> "map<${typeLabel(model.keyType)}, ${typeLabel(model.valueType)}>"
    }

    private fun simpleName(ref: String?): String? =
        ref?.substringAfterLast('.')?.substringBefore('<')?.takeIf { it.isNotBlank() }

    private fun bindingName(binding: ParameterBinding?): String = when (binding) {
        ParameterBinding.Query, null -> "query"
        ParameterBinding.Path -> "path"
        ParameterBinding.Header -> "header"
        ParameterBinding.Cookie -> "cookie"
        ParameterBinding.Body -> "body"
        ParameterBinding.Form -> "form"
        ParameterBinding.Ignored -> "ignored"
    }

    private fun baseId(endpoint: ApiEndpoint): String = when (val metadata = endpoint.metadata) {
        is HttpMetadata -> "http:${metadata.method.name}:${metadata.path}"
        is GrpcMetadata -> "grpc:${metadata.packageName}.${metadata.serviceName}/${metadata.methodName}"
    }

    private fun uniqueId(base: String, used: MutableSet<String>): String {
        if (used.add(base)) return base
        var index = 2
        while (!used.add("$base#$index")) index++
        return "$base#$index"
    }

    private fun parseJson(raw: String): JsonElement =
        runCatching { JsonParser.parseString(raw) }.getOrElse { JsonNull.INSTANCE }

    private fun String?.jsonOrNull(): JsonElement =
        if (this == null) JsonNull.INSTANCE else com.google.gson.JsonPrimitive(this)
}
