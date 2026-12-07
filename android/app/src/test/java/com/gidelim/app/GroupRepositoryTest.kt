package com.gidelim.app

import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.ME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Grup kuralları: yönetici, üye ekleme/çıkarma, silme, ayrılma, Varım/Yokum.
class GroupRepositoryTest {

    @Test
    fun yeniGrup_kuranYoneticiVeUyeOlur() {
        val id = GroupRepository.createGroup("  Test Grubu  ", listOf(1, 2))
        val g = GroupRepository.getGroup(id)!!
        assertEquals("Test Grubu", g.name) // baştaki/sondaki boşluklar silinir
        assertEquals(ME, g.adminId)
        assertTrue(GroupRepository.isAdmin(g))
        assertEquals(listOf(ME, 1, 2), g.memberIds)
        assertTrue(GroupRepository.myGroups().any { it.id == id })
    }

    @Test
    fun yonetici_kisiEklerVeCikarir() {
        val id = GroupRepository.createGroup("Ekle Çıkar", listOf(1))
        GroupRepository.addMembers(id, listOf(2, 3, 1)) // 1 zaten üye, tekrar eklenmemeli
        assertEquals(listOf(ME, 1, 2, 3), GroupRepository.getGroup(id)!!.memberIds)
        GroupRepository.removeMember(id, 2)
        assertFalse(2 in GroupRepository.getGroup(id)!!.memberIds)
    }

    @Test
    fun yonetici_kendiniCikaramaz() {
        val id = GroupRepository.createGroup("Yönetici Kalır", listOf(1))
        GroupRepository.removeMember(id, ME)
        assertTrue(ME in GroupRepository.getGroup(id)!!.memberIds)
    }

    @Test
    fun cikarilanUyeninOylariSilinir() {
        // Örnek veride "Kampüs Ekibi"nin (id 1) yöneticisi Sen; Mert A. (2) ilk planda "varım" demiş
        assertTrue(GroupRepository.plansFor(1).any { 2 in it.going })
        GroupRepository.removeMember(1, 2)
        GroupRepository.plansFor(1).forEach { assertFalse(2 in it.going || 2 in it.notGoing) }
    }

    @Test
    fun oneren_otomatikVarimSayilir() {
        val id = GroupRepository.createGroup("Öneri", listOf(1))
        GroupRepository.proposeEvent(id, 3)
        assertTrue(ME in GroupRepository.plansFor(id).first().going)
    }

    @Test
    fun ayniEtkinlikIkiKezOnerilmez() {
        val id = GroupRepository.createGroup("Tekrar", listOf(1))
        GroupRepository.proposeEvent(id, 5)
        GroupRepository.proposeEvent(id, 5)
        assertEquals(1, GroupRepository.plansFor(id).count { it.eventId == 5 })
    }

    @Test
    fun varimYokum_birbiriniDegistirir() {
        val id = GroupRepository.createGroup("Oy", listOf(1))
        GroupRepository.proposeEvent(id, 6)
        val planId = GroupRepository.plansFor(id).first().id
        GroupRepository.setMyVote(planId, going = false)
        var p = GroupRepository.plansFor(id).first()
        assertTrue(ME in p.notGoing); assertFalse(ME in p.going)
        GroupRepository.setMyVote(planId, going = true)
        p = GroupRepository.plansFor(id).first()
        assertTrue(ME in p.going); assertFalse(ME in p.notGoing)
    }

    @Test
    fun yoneticiSilerse_grupVePlanlariGider() {
        val id = GroupRepository.createGroup("Silinecek", listOf(1))
        GroupRepository.proposeEvent(id, 7)
        GroupRepository.deleteGroup(id)
        assertTrue(GroupRepository.getGroup(id) == null)
        assertTrue(GroupRepository.plansFor(id).isEmpty())
    }

    @Test
    fun yoneticiOlmayan_yonetimYapamaz_amaAyrilabilir() {
        // Örnek veride "Hafta Sonu Kulübü"nün (id 2) yöneticisi Can D. (4)
        val g = GroupRepository.getGroup(2)
        assertNotNull(g)
        assertFalse(GroupRepository.isAdmin(g!!))
        val before = g.memberIds
        GroupRepository.addMembers(2, listOf(6))   // etkisiz olmalı
        GroupRepository.removeMember(2, 5)         // etkisiz olmalı
        GroupRepository.deleteGroup(2)             // etkisiz olmalı
        assertEquals(before, GroupRepository.getGroup(2)!!.memberIds)
        GroupRepository.leaveGroup(2)              // ayrılabilir
        assertFalse(ME in GroupRepository.getGroup(2)!!.memberIds)
        assertFalse(GroupRepository.myGroups().any { it.id == 2 })
    }

    @Test
    fun gruba_oner_aramasi_veZatenOnerildi() {
        val id = GroupRepository.createGroup("Çarşamba Sinema Ekibi", listOf(1))
        // Türkçe harf farkı önemsiz, büyük/küçük harf önemsiz
        assertTrue(GroupRepository.searchMyGroups("carsamba").any { it.id == id })
        assertTrue(GroupRepository.searchMyGroups("SİNEMA").any { it.id == id })
        assertFalse(GroupRepository.searchMyGroups("olmayan grup").any { it.id == id })
        // Boş arama: kullanıcının tüm grupları
        assertEquals(GroupRepository.myGroups().size, GroupRepository.searchMyGroups("  ").size)
        assertFalse(GroupRepository.isProposed(id, 9))
        GroupRepository.proposeEvent(id, 9)
        assertTrue(GroupRepository.isProposed(id, 9))
    }

    // ---- Öneriyi kaldırma: öneren ya da yönetici ----

    @Test
    fun yonetici_herOneriyiKaldirabilir() {
        val id = GroupRepository.createGroup("Kaldırma", listOf(1, 2))
        GroupRepository.proposeEvent(id, 3)
        val plan = GroupRepository.plansFor(id).first { it.eventId == 3 }
        val other = plan.copy(proposedBy = 1)
        assertTrue(GroupRepository.canDeletePlan(other)) // başkasının önerisi ama yöneticiyim
        GroupRepository.deletePlan(plan.id)
        assertFalse(GroupRepository.isProposed(id, 3))
    }

    @Test
    fun uye_kendiOnerisiniKaldirabilir_baskasininkiniKaldiramaz() {
        // Grup 2: yöneticisi Can D. (4), ben üyeyim; plan 3'ü Ece (5) önerdi
        val othersPlan = GroupRepository.plansFor(2).first { it.proposedBy != ME }
        assertFalse(GroupRepository.canDeletePlan(othersPlan))
        GroupRepository.deletePlan(othersPlan.id)
        assertTrue(GroupRepository.plansFor(2).any { it.id == othersPlan.id }) // silinmedi

        GroupRepository.proposeEvent(2, 12)
        val mine = GroupRepository.plansFor(2).first { it.eventId == 12 }
        assertEquals(ME, mine.proposedBy)
        assertTrue(GroupRepository.canDeletePlan(mine))
        GroupRepository.deletePlan(mine.id)
        assertFalse(GroupRepository.isProposed(2, 12))
    }
}
