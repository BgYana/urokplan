package urokplan.client.network

import io.ktor.client.engine.HttpClientEngine

expect fun httpEngine(): HttpClientEngine
