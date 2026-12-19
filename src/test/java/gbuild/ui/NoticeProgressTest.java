package gbuild.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NoticeProgressTest {

    @Test
    void stepByStepPlacingLinesAreProgress() {
        assertTrue(Notice.progress("Colocando Lajota Andar Mágico 2x2 — 54 de 311"));
        assertTrue(Notice.progress("Configurando WIRED Condição negativa: O estado do Mobi NÃO coincide — 1 de 7 (ajusta 1 mobi)"));
        assertTrue(Notice.progress("Levando Esfera Flutuante para 17,11, altura 0.00 — 1 de 9"));
        assertTrue(Notice.progress("   ↳ deixando Esfera Flutuante no estado 1"));
        assertTrue(Notice.progress("Configurando os wireds..."));
        assertTrue(Notice.progress("Levando os mobis para o lugar..."));
        assertTrue(Notice.progress("Lajota posta no quadrado 18,10 (altura 0.00)"));
        assertTrue(Notice.progress("Preset montado."));
        assertTrue(Notice.progress("Colocando 3/9"));
    }

    @Test
    void startEndAndProblemsStayNotices() {
        assertFalse(Notice.progress("Colocando o preset (só ca)..."), "the one notice at the start");
        assertFalse(Notice.progress("Preset colocado: 9 mobis, 7 wireds"));
        assertFalse(Notice.progress("Cópia pronta: 4 mobis, 0 wireds"));
        assertFalse(Notice.progress("Preset parado por erro: sem resposta"));
        assertFalse(Notice.progress("3 mobis não foram colocados: faltam no inventário"));
    }
}
