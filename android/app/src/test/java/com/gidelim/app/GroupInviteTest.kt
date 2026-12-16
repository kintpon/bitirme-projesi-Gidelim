package com.gidelim.app

import com.gidelim.app.data.FakeGroupApi
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.ME
import com.gidelim.app.data.ServerErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Gruba davet: grup kurulunca seçilenlere davet gider; davet edilen Katıl / Reddet der;
// yönetici bekleyen daveti görür ve iptal edebilir. Hatalar koduyla gelir (ekran mesajını seçer).
class GroupInviteTest {

    private lateinit var server: FakeGroupApi

    @Before
    fun setUp() {
        server = FakeGroupApi()
        GroupRepository.api = server
        GroupRepository.clear()
        runSync { GroupRepository.refresh() }
    }

    @Test
    fun grupKurulunca_secilenlereDavetGider_uyeOlmazlar() {
        val id = runSync { GroupRepository.createGroup("Sinema", listOf("u1", "u2")) }
        assertEquals(listOf(ME), GroupRepository.getGroup(id)!!.memberIds)
        assertEquals(setOf("u1", "u2"), GroupRepository.pendingInvites(id).map { it.inviteeId }.toSet())
        assertTrue(GroupRepository.isInvited(id, "u1"))
    }

    @Test
    fun yonetici_bekleyenDavetiIptalEder() {
        val id = runSync { GroupRepository.createGroup("Sinema", listOf("u1")) }
        val invite = GroupRepository.pendingInvites(id).single()
        runSync { GroupRepository.cancelInvite(invite.id) }
        assertTrue(GroupRepository.pendingInvites(id).isEmpty())
        assertFalse(GroupRepository.isInvited(id, "u1"))
    }

    @Test
    fun davetKabul_grupListeyeGelir_davetKaybolur() {
        val gid = server.addGroupOf("u4", "Hafta Sonu Kulübü", listOf("u5"))
        server.inviteAs("u4", gid, ME)
        runSync { GroupRepository.refresh() }
        val invite = GroupRepository.invitesForMe().single()
        assertEquals("Hafta Sonu Kulübü", invite.groupName)
        assertNull(GroupRepository.getGroup(gid))            // henüz üye değilim
        runSync { GroupRepository.respondInvite(invite.id, accept = true) }
        assertTrue(GroupRepository.myGroups().any { it.id == gid })
        assertTrue(ME in GroupRepository.getGroup(gid)!!.memberIds)
        assertTrue(GroupRepository.invitesForMe().isEmpty())
    }

    @Test
    fun davetRet_grubaGirilmez_davetKaybolur() {
        val gid = server.addGroupOf("u4", "Hafta Sonu Kulübü", listOf("u5"))
        server.inviteAs("u4", gid, ME)
        runSync { GroupRepository.refresh() }
        runSync { GroupRepository.respondInvite(GroupRepository.invitesForMe().single().id, accept = false) }
        assertFalse(GroupRepository.myGroups().any { it.id == gid })
        assertTrue(GroupRepository.invitesForMe().isEmpty())
    }

    @Test
    fun engelliKisi_davetEdilemez_digerleriYineDavetEdilir() {
        val id = runSync { GroupRepository.createGroup("Sinema", emptyList()) }
        server.blockedIds.add("u2")
        val error = runCatching { runSync { GroupRepository.inviteMembers(id, listOf("u1", "u2", "u3")) } }.exceptionOrNull()
        assertEquals(ServerErrors.BLOCKED, error?.let { ServerErrors.codeOf(it) })
        assertEquals(setOf("u1", "u3"), GroupRepository.pendingInvites(id).map { it.inviteeId }.toSet())
    }

    @Test
    fun zatenUyeOlan_hataKodu_ALREADY_MEMBER() {
        val id = runSync { GroupRepository.createGroup("Sinema", emptyList()) }
        val error = runCatching { runSync { server.invite(id, ME) } }.exceptionOrNull()
        assertEquals(ServerErrors.ALREADY_MEMBER, error?.let { ServerErrors.codeOf(it) })
    }

    @Test
    fun hataKodlari_mesajIcindenBulunur() {
        assertEquals(ServerErrors.BLOCKED, ServerErrors.codeOf(RuntimeException("""{"code":"P0001","message":"BLOCKED"}""")))
        assertEquals(ServerErrors.NOT_FRIEND, ServerErrors.codeOf(IllegalStateException("NOT_FRIEND")))
        assertNull(ServerErrors.codeOf(RuntimeException("timeout")))
        assertNull(ServerErrors.codeOf(RuntimeException()))
    }
}
