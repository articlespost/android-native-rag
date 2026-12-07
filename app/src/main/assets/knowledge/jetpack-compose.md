# Jetpack Compose

<!-- fonte: https://developer.android.com/develop/ui/compose -->

## O que é o Jetpack Compose

O Jetpack Compose é o toolkit moderno e declarativo do Android para construir interfaces nativas, e é a forma recomendada pelo Google para criar telas novas. Em vez de montar a tela em arquivos XML e alterar as Views depois, você descreve a interface com funções Kotlin anotadas com @Composable, e o Compose cuida de desenhar e atualizar a tela.

O Compose convive com o sistema de Views. Uma tela feita com Views pode exibir conteúdo em Compose com a ComposeView, e uma função composable pode exibir uma View tradicional com o AndroidView.

## Estado e recomposição

Quando um estado lido por uma função composable muda, o Compose executa de novo essa função para atualizar a tela. Esse processo se chama recomposição, e o Compose tenta recompor apenas as funções afetadas pela mudança.

O estado é guardado com mutableStateOf dentro de um remember, que mantém o valor entre recomposições. O rememberSaveable vai além: ele também preserva o valor quando a Activity é recriada, por exemplo numa rotação de tela, salvando o estado num Bundle.

## Elevação de estado

A elevação de estado, ou state hoisting, é o padrão de mover o estado para quem chama a função composable. A função passa a receber o valor atual e um callback para avisar quando ele deve mudar, e fica sem estado próprio. Isso facilita reutilizar, testar e pré-visualizar o componente, e deixa uma única fonte da verdade para aquele estado.

## Efeitos colaterais

Funções composable devem ser livres de efeitos colaterais, porque podem ser executadas várias vezes. Para trabalho que precisa acontecer fora da composição, o Compose oferece APIs de efeitos.

O LaunchedEffect executa uma função suspensa ligada ao ciclo de vida da composição: a coroutine é cancelada quando o composable sai da tela e reiniciada quando uma das chaves muda. O DisposableEffect serve para registrar algo que precisa de limpeza, feita no onDispose. O rememberCoroutineScope fornece um escopo para iniciar coroutines a partir de eventos, como um clique.

## Listas e modifiers

O LazyColumn e o LazyRow compõem e medem apenas os itens visíveis, o que permite listas longas sem desperdício. Informar uma key estável para cada item ajuda o Compose a preservar o estado e as animações quando a lista muda.

Os modifiers decoram ou configuram um composable, por exemplo tamanho, espaçamento, fundo e tratamento de cliques. A ordem dos modifiers importa: aplicar o padding antes ou depois do fundo muda o resultado.

## Material 3 e temas

O Compose traz uma implementação do Material Design 3. O MaterialTheme define o esquema de cores, a tipografia e as formas usadas pelos componentes. No Android 12 ou mais novo, é possível usar cores dinâmicas, que seguem o papel de parede do usuário.
