package gbuild.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NoticeBriefTest {

    @Test
    void keepsOnlyTheFirstSentence() {
        assertEquals("Não achei presets nessa pasta",
                Notice.brief("Não achei presets nessa pasta. Escolha a pasta do G-Presets, do G-Build ou do G-Earth."));
        assertEquals("Isso não é uma lajota", Notice.brief("Isso não é uma lajota. Abra o botão da lajota e escolha de novo."));
        assertEquals("Posição inválida", Notice.brief("Posição inválida. Exemplo: :w=3,5 l=12,30 l"));
    }

    @Test
    void aLongSentenceStopsAtItsFirstPause() {
        assertEquals("Ocultar ligado",
                Notice.brief("Ocultar ligado: clique nos mobis no jogo para escondê-los. Clique de novo aqui para desligar."));
        assertEquals("O fantasma já mostrado não muda",
                Notice.brief("O fantasma já mostrado não muda: mostre-o de novo para deixar o tipo de fora."));
        assertEquals("Clique no primeiro canto", Notice.brief("Clique no primeiro canto, no chão do quarto."));
        assertEquals("Lendo o tamanho dos mobis de parede…",
                Notice.brief("Lendo o tamanho dos mobis de parede... clique em Juntar de novo em instantes."));
    }

    @Test
    void aVeryShortStartTakesTheNextSentenceWithIt() {
        assertEquals("Pronto. Abra o Habbo", Notice.brief("Pronto. Abra o Habbo (ou recarregue a página do jogo)."));
    }

    @Test
    void shortMessagesStayAsTheyAre() {
        assertEquals("Conecte o G-Build ao jogo primeiro", Notice.brief("Conecte o G-Build ao jogo primeiro."));
        assertEquals("Colocando 12 de 40…", Notice.brief("Colocando 12 de 40…"));
        assertEquals("1 mobi voltou a aparecer", Notice.brief("1 mobi voltou a aparecer."));
    }

    @Test
    void anErrorKeepsItsNameAndLeavesTheTechnicalPart() {
        assertEquals("Erro numa ferramenta", Notice.brief("Erro numa ferramenta: java.lang.IllegalStateException: x at y"));
        assertEquals("", Notice.brief(""));
        assertEquals("", Notice.brief(null));
    }

    @Test
    void onlyTheFirstLineCounts() {
        assertEquals("Preset montado", Notice.brief("Preset montado.\n3 mobis faltaram: cadeira, mesa"));
    }

    @Test
    void theRegistroKeepsWhatThePillLeftOut() {
        assertTrue(Notice.cut("Ocultar ligado: clique nos mobis no jogo para escondê-los."));
        assertFalse(Notice.cut("Conecte o G-Build ao jogo primeiro."), "only the full stop went");
        assertFalse(Notice.cut("Colocando 12 de 40…"));
        assertFalse(Notice.cut(null));
    }
}
