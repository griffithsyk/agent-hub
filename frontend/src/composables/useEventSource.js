import { ref, computed } from 'vue'

const MAX_EVENTS = 50

export function useEventSource() {
  const events = ref([])
  let eventSource = null

  const latestEvent = computed(() => {
    const list = events.value
    return list.length > 0 ? list[list.length - 1] : null
  })

  function connect(onMessage, onError) {
    disconnect()

    eventSource = new EventSource('/api/events')

    eventSource.onmessage = (event) => {
      const parsed = parseEvent(event)
      appendEvent(parsed)
      if (typeof onMessage === 'function') {
        onMessage(parsed)
      }
    }

    eventSource.onerror = (event) => {
      if (typeof onError === 'function') {
        onError(event)
      }
    }
  }

  function disconnect() {
    if (eventSource !== null) {
      eventSource.close()
      eventSource = null
    }
  }

  function appendEvent(event) {
    events.value = [...events.value, event].slice(-MAX_EVENTS)
  }

  function parseEvent(event) {
    const data = event.data
    try {
      return {
        ...JSON.parse(data),
        _receivedAt: new Date().toISOString(),
        _type: event.type || 'message',
      }
    } catch {
      return {
        raw: data,
        _receivedAt: new Date().toISOString(),
        _type: event.type || 'message',
      }
    }
  }

  return {
    events,
    latestEvent,
    connect,
    disconnect,
  }
}
