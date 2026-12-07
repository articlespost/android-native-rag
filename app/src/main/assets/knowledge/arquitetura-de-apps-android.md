# Arquitetura de Apps Android

<!-- fonte: https://developer.android.com/topic/architecture -->

## Princípios

O guia oficial de arquitetura do Android se apoia em alguns princípios. O primeiro é a separação de responsabilidades: Activities e Fragments devem cuidar apenas da interface e da interação com o sistema, sem concentrar a lógica do app. O segundo é guiar a interface por modelos de dados, de preferência persistentes, para que o app continue funcionando quando o sistema destrói o processo.

Outros dois princípios são a fonte única da verdade, em que cada tipo de dado tem um único dono responsável por alterá-lo, e o fluxo de dados unidirecional, em que o estado desce em direção à interface e os eventos sobem em direção à fonte dos dados.

## Camadas

A arquitetura recomendada tem uma camada de interface e uma camada de dados. A camada de interface exibe os dados na tela e é formada pelos elementos visuais e pelos detentores de estado, como o ViewModel. A camada de dados contém a lógica de negócio e expõe os dados do app.

Entre as duas, pode existir uma camada de domínio opcional, com casos de uso que encapsulam lógica de negócio complexa ou reutilizada por vários ViewModels.

## ViewModel

O ViewModel guarda o estado de uma tela e sobrevive a mudanças de configuração, como a rotação da tela. Ele expõe o estado como um objeto imutável, normalmente por um StateFlow, e recebe os eventos da interface por funções públicas.

Um ViewModel não deve guardar referência a uma Activity, a um Fragment, a uma View ou ao Context deles, porque vive mais do que essas instâncias e causaria vazamento de memória. Para trabalho assíncrono, ele usa o viewModelScope.

## Repositórios e fontes de dados

Os repositórios expõem os dados ao restante do app, centralizam as alterações, resolvem conflitos entre fontes diferentes e escondem de onde os dados vêm. Cada fonte de dados, como um banco local, um arquivo ou uma API de rede, deve cuidar de uma única origem.

## Injeção de dependências

Para que as classes recebam as dependências de que precisam, em vez de criá-las, o guia recomenda injeção de dependências. O Hilt é a biblioteca recomendada para isso no Android, mas a injeção também pode ser feita manualmente, com um contêiner que cria e entrega as instâncias.
