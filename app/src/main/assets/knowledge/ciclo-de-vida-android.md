# Ciclo de Vida no Android

<!-- fonte: https://developer.android.com/guide/components/activities/activity-lifecycle -->

## Callbacks da Activity

Uma Activity passa por estados ao longo da vida, e o sistema avisa cada mudança por callbacks. O onCreate é chamado na criação e é onde a interface é configurada. O onStart é chamado quando a Activity fica visível, e o onResume quando ela passa a receber a interação do usuário.

No caminho inverso, o onPause é chamado quando a Activity perde o foco, o onStop quando ela deixa de ficar visível, e o onDestroy antes de ela ser destruída, seja porque o usuário a fechou, seja por uma mudança de configuração.

## Mudanças de configuração

Uma mudança de configuração, como girar a tela, trocar o idioma ou ativar o modo escuro, faz o sistema destruir e recriar a Activity por padrão. Os dados guardados na própria Activity se perdem nesse processo.

O ViewModel sobrevive à recriação e mantém o estado da tela. Para valores pequenos que também precisam sobreviver, o Compose oferece o rememberSaveable, e o ViewModel pode usar o SavedStateHandle.

## Morte do processo

Quando o app está em segundo plano e o sistema precisa de memória, ele pode encerrar o processo inteiro. Nesse caso, nem o ViewModel sobrevive. O estado pequeno salvo com SavedStateHandle ou rememberSaveable é restaurado quando o usuário volta, e os dados importantes devem estar persistidos em disco, por exemplo num banco local.

## Coleta consciente do ciclo de vida

Fluxos de dados coletados pela interface devem parar quando o app vai para segundo plano, para não gastar recursos nem atualizar uma tela invisível. No Compose, o collectAsStateWithLifecycle faz isso. Nas Views, a coleta deve ficar dentro de um repeatOnLifecycle com o estado STARTED.

## Thread principal e ANR

A thread principal desenha a interface e processa os toques. Trabalho demorado nela, como ler arquivos ou acessar a rede, causa travamentos. Se a thread principal fica bloqueada e o app não responde a um evento de entrada em cerca de 5 segundos, o sistema mostra o erro ANR, Application Not Responding. Em builds de desenvolvimento, o StrictMode ajuda a encontrar acessos a disco e rede feitos na thread principal.
