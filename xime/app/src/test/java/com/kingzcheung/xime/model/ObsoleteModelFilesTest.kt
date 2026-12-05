package com.kingzcheung.xime.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsoleteModelFilesTest {

    @Test
    fun `removes onnx after mnn model is in place`() {
        val toDelete = ModelStorage.obsoleteToDelete(
            "predictive-text-small",
            present = setOf("vocab.json", "model.mnn", "model_int8_dynamic.onnx"),
            newModelPresent = true
        )
        assertEquals(listOf("model_int8_dynamic.onnx"), toDelete)
    }

    @Test
    fun `keeps files when new model is missing`() {
        val toDelete = ModelStorage.obsoleteToDelete(
            "predictive-text-small",
            present = setOf("vocab.json", "model_int8_dynamic.onnx"),
            newModelPresent = false
        )
        assertTrue("新权重不在时不能删旧文件", toDelete.isEmpty())
    }

    @Test
    fun `unknown model id deletes nothing`() {
        val toDelete = ModelStorage.obsoleteToDelete(
            "unknown-model",
            present = setOf("encoder.mnn", "encoder.int8.onnx"),
            newModelPresent = true
        )
        assertTrue(toDelete.isEmpty())
    }

    @Test
    fun `already clean directory yields nothing`() {
        val toDelete = ModelStorage.obsoleteToDelete(
            "predictive-text-small",
            present = setOf("model.mnn", "vocab.json"),
            newModelPresent = true
        )
        assertTrue(toDelete.isEmpty())
    }
}
