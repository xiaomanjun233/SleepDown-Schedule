package com.xiaomanjun.sleepdownschedule.feature.agent
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import com.sun.net.httpserver.HttpServer
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiTaskWorkspace
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.files.encodeAgentImageAttachment
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DayAgentImageAndRecallTest {
    @Test
    fun cleanupFailsOnlyAbandonedInputsEvenWhenALiveRequestIsOld() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.agentDao()
            val user = AgentMessageEntity(scheduleId = 1, sessionDate = "2026-12-15", role = "user",
                content = "提问", createdAt = 100, status = "PENDING")
            val live = dao.insertMessage(user)
            val stale = dao.insertMessage(user.copy(createdAt = 110))
            val recent = dao.insertMessage(user.copy(createdAt = 210))
            dao.failPendingMessagesBefore(200, listOf(live))
            val statuses = dao.getAllMessages().associate { it.id to it.status }
            assertEquals(mapOf(live to "PENDING", stale to "FAILED", recent to "PENDING"), statuses)
            dao.failPendingMessagesBefore(200, emptyList())
            assertEquals("FAILED", dao.getAllMessages().single { it.id == live }.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun aTurnCannotPublishAnAnswerAfterASupplementWasRecalled() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.agentDao()
            val user = AgentMessageEntity(scheduleId = 1, sessionDate = "2026-12-15", role = "user",
                content = "提问", createdAt = 100, status = "PENDING")
            val first = dao.insertMessage(user)
            val extra = dao.insertMessage(user.copy(content = "补充", createdAt = 200))
            val answer = user.copy(role = "assistant", content = "回答", createdAt = 300, status = "READY")
            dao.deleteMessagesByIds(listOf(extra))
            val failed = runCatching { dao.completeTurn(listOf(first, extra), answer) }
            assertTrue(failed.isFailure)
            assertEquals("PENDING", dao.getAllMessages().single().status)
            dao.completeTurn(listOf(first), answer)
            dao.failPendingInput(first, 1, user.sessionDate)
            assertEquals(listOf("READY", "READY"), dao.getAllMessages().map { it.status })
        } finally {
            db.close()
        }
    }

    @Test
    fun encodeAgentImageAttachmentNormalizesLargePngToJpegWithinLimit() {
        val bitmap = Bitmap.createBitmap(2400, 1400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        Canvas(bitmap).drawColor(Color.argb(180, 30, 120, 240))
        val pngBytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
        val file = AiImportFile(Uri.EMPTY, "schedule.png", "image/png", pngBytes)
        val encoded = encodeAgentImageAttachment(file)
        assertEquals("image/jpeg", encoded.mimeType)
        val decoded = Base64.decode(encoded.base64, Base64.NO_WRAP)
        assertTrue(decoded.isNotEmpty())
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(decoded, 0, decoded.size, options)
        assertTrue(maxOf(options.outWidth, options.outHeight) <= 1800)
    }

    @Test
    fun appendAgentSystemInstructionKeepsAllSystemMessagesAtFront() {
        val base = listOf(
            buildJsonObject { put("role", "system"); put("content", "sys-1") },
            agentUserMessage("你好", listOf(AgentImageAttachment("image/jpeg", "AQ==", "a.jpg"))),
            buildJsonObject { put("role", "assistant"); put("content", "好的") },
        )
        val updated = appendAgentSystemInstruction(base, "sys-stage")
        assertEquals(listOf("system", "system", "user", "assistant"), updated.map {
            it["role"]!!.jsonPrimitive.content
        })
        assertEquals("sys-stage", updated[1]["content"]!!.jsonPrimitive.content)
    }

    @Test
    fun mimoChatBodyUsesCompletionBudgetAndOmitsStrictToolsOnImageOnlyWorkspace() {
        val context = RuntimeEnvironment.getApplication()
        val workspace = AiMaterialWorkspace.fromPages(
            "本轮附件",
            "",
            listOf(RenderedPageImage(0, "image/jpeg", "AQ=="))
        ).apply {
            taskWorkspace = AiTaskWorkspace(context)
        }
        try {
            val mimoSettings = AiImportSettings(profile = AiProviderPresets.mimo, apiKey = "test-key")
            val messages = appendAgentSystemInstruction(
                listOf(
                    buildJsonObject { put("role", "system"); put("content", "system-prompt") },
                    agentUserMessage("帮我看下课表", listOf(AgentImageAttachment("image/jpeg", "AQ==", "photo.jpg")))
                ),
                "stage-prompt"
            )
            val body = Json.parseToJsonElement(
                DayAgentChatTransport().agentBody(
                    settings = mimoSettings,
                    messages = messages,
                    stream = true,
                    includeTools = true,
                    materials = workspace
                )
            ).jsonObject
            assertEquals(131072, body["max_completion_tokens"]!!.jsonPrimitive.int)
            val roles = body["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content }
            assertEquals(listOf("system", "system", "user"), roles)
            val tools = body["tools"]!!.jsonArray
            val toolNames = tools.map { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }
            assertFalse("READ_IMPORT_MATERIAL" in toolNames)
            assertTrue("VIEW_IMPORT_DETAIL" in toolNames)
            assertTrue(tools.none { it.jsonObject["function"]!!.jsonObject.containsKey("strict") })
        } finally {
            workspace.close()
        }
    }

    @Test
    fun thirdPartyResponsesOmitsImageDetailHigh() = runBlocking {
        val requests = mutableListOf<JsonObject>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/responses") { exchange ->
            requests += Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject
            val body = buildJsonObject {
                put("status", "completed")
                put("output", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "message")
                        put("role", "assistant")
                        put("content", buildJsonArray {
                            add(buildJsonObject { put("type", "output_text"); put("text", "已识别图片") })
                        })
                    })
                })
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            val runner = OpenAiResponsesAgentRunner()
            val thirdParty = AiImportSettings(
                profile = AiProviderPresets.mimo.copy(
                    baseUrl = "http://127.0.0.1:${server.address.port}",
                    responsesPath = "responses",
                    endpointStyle = AiEndpointStyle.RESPONSES
                ),
                apiKey = "unit-test"
            )
            runner.chat(
                settings = thirdParty,
                chatMessages = listOf(agentUserMessage("看图", listOf(AgentImageAttachment("image/jpeg", "AQ==", "p.jpg")))),
                includeMemoryTool = false,
                onStatus = {},
                onDelta = {},
                onStreamReset = {},
                executeTool = { error("no tools expected") },
                telemetry = DayAgentTurnTelemetry("mimo", elapsedRealtime = { 100L })
            )
            val inputContent = requests.single()["input"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
            val imagePart = inputContent.first { it.jsonObject["type"]!!.jsonPrimitive.content == "input_image" }.jsonObject
            assertFalse(imagePart.containsKey("detail"))
            assertEquals(131072, requests.single()["max_output_tokens"]!!.jsonPrimitive.int)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun dayAgentRepositoryRecallDeletesTurnAndSubsequentRepliesWhileRestoringImages() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val dao = db.agentDao()
        val attachmentDir = File(context.filesDir, "agent_attachments").apply { mkdirs() }
        attachmentDir.listFiles()?.forEach { it.delete() }

        try {
            val firstFileName = "11111111-1111-4111-8111-111111111111.jpg"
            val secondFileName = "22222222-2222-4222-8222-222222222222.png"
            val firstBytes = byteArrayOf(1, 2, 3, 4)
            val secondBytes = byteArrayOf(5, 6, 7, 8)
            File(attachmentDir, firstFileName).writeBytes(firstBytes)
            File(attachmentDir, secondFileName).writeBytes(secondBytes)

            val date = LocalDate.of(2026, 11, 26)
            val dateStr = date.toString()
            val scheduleId = 1
            val u1 = dao.insertMessage(AgentMessageEntity(scheduleId = scheduleId, sessionDate = dateStr, role = "user", content = agentMessageContent("第一问", listOf(firstFileName)), createdAt = 100, status = "READY"))
            val a1 = dao.insertMessage(AgentMessageEntity(scheduleId = scheduleId, sessionDate = dateStr, role = "assistant", content = "第一答", createdAt = 200, status = "READY"))
            val u2 = dao.insertMessage(AgentMessageEntity(scheduleId = scheduleId, sessionDate = dateStr, role = "user", content = agentMessageContent("第二问", listOf(secondFileName)), createdAt = 300, status = "READY"))
            val a2 = dao.insertMessage(AgentMessageEntity(scheduleId = scheduleId, sessionDate = dateStr, role = "assistant", content = "第二答", createdAt = 400, status = "READY"))

            val repo = DayAgentRepository(context, db)
            val recalled = repo.recallMessage(scheduleId, date, u2)
            assertNotNull(recalled)
            assertEquals("第二问", recalled!!.text)
            assertEquals(listOf(u2, a2), recalled.deletedMessageIds)
            assertEquals(1, recalled.images.size)
            assertEquals("image/png", recalled.images.single().mimeType)
            assertArrayEquals(secondBytes, Base64.decode(recalled.images.single().base64, Base64.NO_WRAP))
            assertFalse(File(attachmentDir, secondFileName).exists())
            assertTrue(File(attachmentDir, firstFileName).exists())
            assertEquals(listOf(u1, a1), dao.getSessionMessages(scheduleId, dateStr).map { it.id })
        } finally {
            attachmentDir.listFiles()?.forEach { it.delete() }
            db.close()
        }
    }
}
