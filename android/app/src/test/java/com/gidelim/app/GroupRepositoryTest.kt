package com.gidelim.app

import com.gidelim.app.data.FakeGroupApi
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.ME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Grup kuralları (sahte sunucuyla): yönetici, üye ekleme/çıkarma, silme, ayrılma, Varım/Yokum.
// Her test boş bir sunucuyla başlar. Kişiler: FakeUsers (u1 Elif, u2 Mert, u3 Zeynep, u4 Can, u5 Selin...).
class GroupRepositoryTest {

    private lateinit var server: FakeGroupApi

    @Before
    fun setUp() {
        server = FakeGroupApi()
        GroupRepository.api = server
        GroupRepository.clear()
        runSync { GroupRepository.refresh() }
    }

    // Grubu kur; seçilen arkadaşlara davet gider, onlar da kabul etmiş olsun (üye olurlar)
    private fun create(name: String, members: List<String>): Int {
        val id = runSync { GroupRepository.createGroup(name, members) }
        members.forEach { server.acceptInviteAs(it, id) }
        runSync { GroupRepository.refresh() }
        return id
    }

    @Test
    fun yeniKullanici_grubuYok() {
        assertTrue(GroupRepository.loaded)
        assertTrue(GroupRepository.myGroups().isEmpty())
    }

    @Test
    fun yeniGrup_kuranYoneticiVeUyeOlur() {
        val id = create("  Test Grubu  ", listOf("u1", "u2"))
        val g = GroupRepository.getGroup(id)!!
        assertEquals("Test Grubu", g.name) // baştaki/sondaki boşluklar silinir
        assertEquals(ME, g.adminId)
        assertTrue(GroupRepository.isAdmin(g))
        assertEquals(listOf(ME, "u1", "u2"), g.memberIds)
        assertTrue(GroupRepository.myGroups().any { it.id == id })
    }

    @Test
    fun yonetici_davetEder_kabulEdenUyeOlur_veCikarabilir() {
        val id = create("Ekle Çıkar", listOf("u1"))
        runSync { GroupRepository.inviteMembers(id, listOf("u2", "u3", "u1")) } // u1 zaten üye, davet edilmez
        assertEquals(listOf(ME, "u1"), GroupRepository.getGroup(id)!!.memberIds) // davet, doğrudan ekleme değil
        assertEquals(listOf("u2", "u3"), GroupRepository.pendingInvites(id).map { it.inviteeId })
        server.acceptInviteAs("u2", id); server.acceptInviteAs("u3", id)
        runSync { GroupRepository.refresh() }
        assertEquals(listOf(ME, "u1", "u2", "u3"), GroupRepository.getGroup(id)!!.memberIds)
        runSync { GroupRepository.removeMember(id, "u2") }
        assertFalse("u2" in GroupRepository.getGroup(id)!!.memberIds)
    }

    @Test
    fun yonetici_kendiniCikaramaz() {
        val id = create("Yönetici Kalır", listOf("u1"))
        runSync { GroupRepository.removeMember(id, ME) }
        assertTrue(ME in GroupRepository.getGroup(id)!!.memberIds)
    }

    @Test
    fun cikarilanUyeninOyuSayilmaz() {
        val id = create("Oy Sayımı", listOf("u1", "u2"))
        runSync { GroupRepository.proposeEvent(id, 3) }
        val planId = GroupRepository.plansFor(id).first().id
        server.voteAs("u2", planId, going = true)
        runSync { GroupRepository.refresh() }
        assertTrue("u2" in GroupRepository.plansFor(id).first().going)
        runSync { GroupRepository.removeMember(id, "u2") }
        GroupRepository.plansFor(id).forEach { assertFalse("u2" in it.going || "u2" in it.notGoing) }
    }

    @Test
    fun oneren_otomatikVarimSayilir() {
        val id = create("Öneri", listOf("u1"))
        runSync { GroupRepository.proposeEvent(id, 3) }
        val plan = GroupRepository.plansFor(id).first()
        assertTrue(ME in plan.going)
        assertEquals(ME, plan.proposedBy)
    }

    @Test
    fun ayniEtkinlikIkiKezOnerilmez() {
        val id = create("Tekrar", listOf("u1"))
        runSync { GroupRepository.proposeEvent(id, 5) }
        runSync { GroupRepository.proposeEvent(id, 5) }
        assertEquals(1, GroupRepository.plansFor(id).count { it.eventId == 5 })
    }

    @Test
    fun varimYokum_birbiriniDegistirir() {
        val id = create("Oy", listOf("u1"))
        runSync { GroupRepository.proposeEvent(id, 6) }
        val planId = GroupRepository.plansFor(id).first().id
        runSync { GroupRepository.setMyVote(planId, going = false) }
        var p = GroupRepository.plansFor(id).first()
        assertTrue(ME in p.notGoing); assertFalse(ME in p.going)
        runSync { GroupRepository.setMyVote(planId, going = true) }
        p = GroupRepository.plansFor(id).first()
        assertTrue(ME in p.going); assertFalse(ME in p.notGoing)
    }

    @Test
    fun yoneticiSilerse_grupVePlanlariGider() {
        val id = create("Silinecek", listOf("u1"))
        runSync { GroupRepository.proposeEvent(id, 7) }
        runSync { GroupRepository.deleteGroup(id) }
        assertNull(GroupRepository.getGroup(id))
        assertTrue(GroupRepository.plansFor(id).isEmpty())
    }

    @Test
    fun yoneticiOlmayan_yonetimYapamaz_amaAyrilabilir() {
        // Can D. (u4) yönetici, ben ve Selin (u5) üyeyiz
        val id = server.addGroupOf("u4", "Hafta Sonu Kulübü", listOf(ME, "u5"))
        runSync { GroupRepository.refresh() }
        val g = GroupRepository.getGroup(id)
        assertNotNull(g)
        assertFalse(GroupRepository.isAdmin(g!!))
        val before = g.memberIds
        runSync { GroupRepository.inviteMembers(id, listOf("u6")) } // etkisiz olmalı
        runSync { GroupRepository.removeMember(id, "u5") }        // etkisiz olmalı
        runSync { GroupRepository.deleteGroup(id) }               // etkisiz olmalı
        assertEquals(before, GroupRepository.getGroup(id)!!.memberIds)
        runSync { GroupRepository.leaveGroup(id) }                // ayrılabilir
        assertNull(GroupRepository.getGroup(id))                   // artık benim grubum değil
        assertFalse(GroupRepository.myGroups().any { it.id == id })
    }

    @Test
    fun yoneticiAyrilirsa_yonetimEnEskiUyeyeGecer() {
        val id = create("Devir", listOf("u1", "u2"))
        runSync { GroupRepository.leaveGroup(id) }
        assertNull(GroupRepository.getGroup(id)) // ben artık üye değilim
        assertEquals("u1", server.adminOf(id))     // grup duruyor, yönetici ilk katılan Elif
    }

    @Test
    fun tekBasinaYoneticiAyrilirsa_grupSilinir() {
        val id = create("Yalnız", emptyList())
        runSync { GroupRepository.proposeEvent(id, 4) }
        runSync { GroupRepository.leaveGroup(id) }
        assertNull(GroupRepository.getGroup(id))
        assertTrue(GroupRepository.plansFor(id).isEmpty())
    }

    @Test
    fun gruba_oner_aramasi_veZatenOnerildi() {
        val id = create("Çarşamba Sinema Ekibi", listOf("u1"))
        // Türkçe harf farkı önemsiz, büyük/küçük harf önemsiz
        assertTrue(GroupRepository.searchMyGroups("carsamba").any { it.id == id })
        assertTrue(GroupRepository.searchMyGroups("SİNEMA").any { it.id == id })
        assertFalse(GroupRepository.searchMyGroups("olmayan grup").any { it.id == id })
        // Boş arama: kullanıcının tüm grupları
        assertEquals(GroupRepository.myGroups().size, GroupRepository.searchMyGroups("  ").size)
        assertFalse(GroupRepository.isProposed(id, 9))
        runSync { GroupRepository.proposeEvent(id, 9) }
        assertTrue(GroupRepository.isProposed(id, 9))
    }

    @Test
    fun adlar_uyelerdenGelir_benSenim() {
        val id = create("Adlar", listOf("u3"))
        assertEquals("Zeynep T.", GroupRepository.nameOf("u3"))
        assertEquals("?", GroupRepository.nameOf(null))
        assertTrue(GroupRepository.nameOf(ME) in listOf("Sen", "You"))
        assertNotNull(GroupRepository.getGroup(id))
    }

    @Test
    fun oneriyiSil_kendiOnerimVeYoneticiyken() {
        val id = create("Silme", listOf("u1"))
        runSync { GroupRepository.proposeEvent(id, 3) }
        val plan = GroupRepository.plansFor(id).first()
        assertTrue(GroupRepository.canDeletePlan(plan))
        runSync { GroupRepository.deletePlan(plan.id) }
        assertTrue(GroupRepository.plansFor(id).isEmpty())
    }

    @Test
    fun baskasininOnerisi_uyeSilemez_yoneticiSiler() {
        // Can D. (u4) yönetici; Selin'in (u5) önerisini ben silemem, kendi önerimi silebilirim
        val gid = server.addGroupOf("u4", "Kulüp", listOf(ME, "u5"))
        val selinin = server.suggestAs("u5", gid, 3)
        runSync { GroupRepository.refresh() }
        val p = GroupRepository.plansFor(gid).first { it.id == selinin }
        assertFalse(GroupRepository.canDeletePlan(p))
        runSync { GroupRepository.deletePlan(selinin) } // etkisiz
        assertTrue(GroupRepository.plansFor(gid).any { it.id == selinin })
        runSync { GroupRepository.proposeEvent(gid, 4) }
        val benim = GroupRepository.plansFor(gid).first { it.eventId == 4 }
        assertTrue(GroupRepository.canDeletePlan(benim))
        // Kendi grubumda (yöneticiyim) başkasının önerisini silebilirim
        val mine = create("Benim Grubum", listOf("u2"))
        val mertin = server.suggestAs("u2", mine, 5)
        runSync { GroupRepository.refresh() }
        assertTrue(GroupRepository.canDeletePlan(GroupRepository.plansFor(mine).first { it.id == mertin }))
        runSync { GroupRepository.deletePlan(mertin) }
        assertTrue(GroupRepository.plansFor(mine).none { it.id == mertin })
    }

    @Test
    fun cikista_gruplarTemizlenir() {
        create("Temizlik", listOf("u1"))
        GroupRepository.clear()
        assertFalse(GroupRepository.loaded)
        assertTrue(GroupRepository.myGroups().isEmpty())
    }
}
