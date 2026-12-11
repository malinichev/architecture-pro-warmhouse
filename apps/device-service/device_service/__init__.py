"""Сервис устройств экосистемы «Тёплый дом».

Пакет реализует доменную модель, репозиторий, сценарии и HTTP-слой
без внешних зависимостей: только стандартная библиотека Python.
"""

from .domain import Capability, Command, Device

__all__ = ["Capability", "Command", "Device"]
