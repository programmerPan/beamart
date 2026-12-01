BeamArt Windows 产线工具（原型）

需要 Windows 10/11、Python 3.10+（构建时）、Android 官方 platform-tools、对应设备 USB ADB 驱动。
1. 在 Windows 双击 build-windows.bat，联网安装打包依赖并生成 EXE。
2. 将官方 platform-tools 文件夹放到 dist/BeamArt-Factory/ 下，与 EXE 同级。
3. 启动投影仪上的离线授权测试 App，USB 连接电脑，允许 USB 调试。
4. 检查设备；采集申请 ZIP；将 ZIP 发给授权方。
5. 授权方解压申请后，用 license-tool.py sign 签发，将输出的许可证 JSON 压成 ZIP 返回。
6. 工厂选择授权 ZIP，工具按设备身份自动匹配导入，再查询激活结果。
7. reports 保存每次操作的结果。采集/导入最多并发 4 台，失败设备可重新操作。

运行时不需要互联网，USB 转发只连接本机；APK 服务在设备 8080–8085 端口自动查找。
工具不包含厂商私钥，也不能自行生成许可证。工厂无需安装签发工具。
先烧录最终固件，再逐台生成身份。不要复制激活后的用户数据。
目前不包含 APK 自动安装、产线条码关联、自动启动 App、工厂额度管理。
macOS 环境只完成源码和接口逻辑验证；Windows EXE 需要在 Windows 构建及实机验收。
正式出厂应关闭不必要的 USB 调试权限，具体由固件团队配置。
