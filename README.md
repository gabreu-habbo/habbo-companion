# Habbo Companion

App para Windows que fica ao lado do Habbo e ajuda a construir quartos:

- **Personagem:** visuais salvos, provador, danças, gestos, placas e missão, e quem está no quarto.
- **Build:** mover, copiar, pendurar na parede e apagar mobis, com um fantasma que mostra onde eles vão parar antes de Alocar.
- **Presets:** exportar um pedaço do quarto e colocar de novo em outro lugar, com wireds.

Feito por -Gabreu. A interface é em português.

## Requisitos

- Windows 10 ou 11 (64 bits).
- O Habbo aberto pelo navegador ou pelo app oficial.

## Instalar

Baixe o instalador em **Releases**, abra e aceite o pedido de administrador. Ele instala em
`C:\Program Files\Habbo Companion` e cria um atalho na Área de Trabalho.

Os seus presets ficam em `%APPDATA%\Habbo Companion\presets`: atualizar ou desinstalar o app não apaga essa pasta.

## Compilar

Precisa do JDK 21 em `%USERPROFILE%\.jdks\jdk-21*` e do G-Earth (Windows x64) em
`%USERPROFILE%\Downloads\G-Earth-windows-x64`. O Companion usa o motor de conexão do G-Earth.

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1 -Test
powershell -ExecutionPolicy Bypass -File tools\package.ps1
```

O primeiro comando compila e roda os testes. O segundo gera `dist\Instalar-Habbo-Companion.exe`.

## Cuidados

O app faz uma ação por clique, com intervalos seguros entre os pacotes. Não tem automação de cliques, flood
nem repetição sozinha. Mesmo assim, ferramentas de terceiros podem ir contra as regras do Habbo: use por sua conta.

## Créditos e aviso

- Motor de conexão: [G-Earth](https://github.com/G-Realm/G-Earth), de sirjonasxx (licença MIT, em `licenses/`).
- Feito por fãs. Não tem ligação com a Sulake nem é aprovado por ela. Habbo é marca da Sulake.
