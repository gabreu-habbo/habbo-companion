package gbuild.ui;

import org.junit.jupiter.api.Test;

import static gbuild.ui.Notice.Tone.*;
import static org.junit.jupiter.api.Assertions.*;

class NoticeTest {

    @Test
    void failuresAreErrors() {
        assertEquals(ERROR, Notice.toneOf("Cópia parada por erro: sem permissão"));
        assertEquals(ERROR, Notice.toneOf("Não consegui ler Users."));
        assertEquals(ERROR, Notice.toneOf("O jogo não aceitou agora. Tente de novo."));
        assertEquals(ERROR, Notice.toneOf("Não consegui preparar a conexão: o Habbo Companion precisa poder editar o arquivo hosts do Windows."));
        assertEquals(ERROR, Notice.toneOf("Preset não salvo: nome vazio"));
    }

    @Test
    void thingsToFixFirstAreWarnings() {
        assertEquals(WARN, Notice.toneOf("Entre num quarto primeiro."));
        assertEquals(WARN, Notice.toneOf("Escolha os mobis primeiro."));
        assertEquals(WARN, Notice.toneOf("Uma ação por segundo: espere um instante."));
        assertEquals(WARN, Notice.toneOf("Esse código não é um look do Habbo."));
        assertEquals(WARN, Notice.toneOf("O Habbo fechou. Quando abrir de novo eu reconecto sozinho."));
    }

    @Test
    void doneThingsAreOk() {
        assertEquals(OK, Notice.toneOf("Look \"Festa\" salvo."));
        assertEquals(OK, Notice.toneOf("Conectado ao Habbo. Entre num quarto."));
        assertEquals(OK, Notice.toneOf("Piso copiado."));
        assertEquals(OK, Notice.toneOf("Dados dos mobis carregados."));
        assertEquals(OK, Notice.toneOf("Pronto. Abra o Habbo (ou recarregue a página do jogo)."));
    }

    @Test
    void askingForAClickIsAPrompt() {
        assertEquals(PROMPT, Notice.toneOf("Clique no chão do quarto."));
        assertEquals(PROMPT, Notice.toneOf("Agora o outro canto."));
    }

    @Test
    void everythingElseIsInfo() {
        assertEquals(INFO, Notice.toneOf("Carregando o inventário..."));
        assertEquals(INFO, Notice.toneOf("O Habbo abriu: esperando o login terminar..."));
        assertEquals(INFO, Notice.toneOf(""));
        assertEquals(INFO, Notice.toneOf(null));
    }
}
