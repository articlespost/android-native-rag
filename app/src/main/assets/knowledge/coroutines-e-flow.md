# Coroutines e Flow no Kotlin

<!-- fonte: https://developer.android.com/kotlin/coroutines -->

## Coroutines e funções suspensas

As coroutines são a forma recomendada de fazer programação assíncrona no Android. Uma função marcada com suspend pode pausar a execução sem bloquear a thread, por exemplo enquanto espera uma resposta da rede, e continuar depois do ponto em que parou. Coroutines são leves: é possível ter milhares delas rodando ao mesmo tempo.

## Concorrência estruturada

Toda coroutine roda dentro de um CoroutineScope. Coroutines iniciadas dentro de outra viram filhas dela. Quando o escopo é cancelado, todas as coroutines filhas também são canceladas, e um erro numa filha é propagado para o pai. Isso evita trabalho esquecido rodando em segundo plano.

No Android, o viewModelScope é cancelado quando o ViewModel é destruído, e o lifecycleScope é cancelado quando o ciclo de vida da Activity ou do Fragment termina. O GlobalScope deve ser evitado, porque as coroutines iniciadas nele não ficam ligadas a nenhum ciclo de vida.

## Dispatchers

O dispatcher decide em qual thread a coroutine roda. O Dispatchers.Main roda na thread principal e é usado para atualizar a interface. O Dispatchers.IO é otimizado para operações que bloqueiam esperando algo, como ler arquivos, acessar o banco de dados e chamar a rede. O Dispatchers.Default é otimizado para trabalho pesado de CPU, como ordenar listas grandes ou processar dados.

A função withContext troca o dispatcher de um trecho de código. Uma boa prática é que cada função suspensa seja segura para chamar da thread principal, fazendo ela mesma a troca para o dispatcher adequado.

## Cancelamento

O cancelamento de coroutines é cooperativo. As funções suspensas da biblioteca kotlinx.coroutines verificam o cancelamento, mas um laço longo que não chama nenhuma delas precisa verificar por conta própria, com ensureActive ou isActive.

O cancelamento é sinalizado com uma CancellationException. Capturar essa exceção sem relançá-la, por exemplo com um catch genérico, quebra o cancelamento estruturado.

## Flow e StateFlow

Um Flow é um fluxo assíncrono de valores. Ele é frio: o código que produz os valores só executa quando alguém coleta o fluxo. Operadores como map e filter transformam os valores, e o flowOn muda o dispatcher da parte que produz os dados.

O StateFlow é um fluxo quente que sempre guarda o valor atual, e é a forma recomendada de expor o estado da interface a partir de um ViewModel. O SharedFlow serve para emitir eventos para vários coletores. Na interface, a coleta deve respeitar o ciclo de vida, com collectAsStateWithLifecycle no Compose ou repeatOnLifecycle nas Views.
